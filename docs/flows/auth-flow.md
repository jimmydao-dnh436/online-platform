# Luồng xử lý `register` và `login`: sequence, activity và Spring Security

Cập nhật lần cuối: 2026-10-15. File ghi chú cá nhân (tiếng Việt, tên lớp giữ tiếng Anh).
Hợp đồng API chính thức: [docs/api/auth-api.md](../api/auth-api.md) (mục 5.1 và 5.2).

Nội dung dựa trên code hiện tại và đã được kiểm chứng bằng cách chạy app thật trên PostgreSQL với
`logging.level.org.springframework.security=DEBUG`. Danh sách filter ở mục 3 là danh sách in ra từ log, không phải suy đoán.

Mermaid hiển thị trên GitHub, hoặc trong VS Code với extension hỗ trợ Mermaid.

## 1. Ai viết cái gì

Quy ước màu trong các activity diagram: **xanh lá** = code tự viết, **xanh dương** = Spring Security,
**xám** = Spring Framework khác (MVC, Data, Transaction, Validation).

| Thành phần | Tự viết hay có sẵn | Vai trò |
|---|---|---|
| `SecurityConfig.securityFilterChain` | Tự viết (cấu hình) | Quyết định filter nào chạy và rule nào áp dụng |
| `SecurityConfig.authenticationManager` | Tự viết (1 dòng) | Mở lối vào `AuthenticationManager` của Boot cho `LoginService` |
| `JwtConfig` (`SecretKey`, `JwtEncoder`, `JwtDecoder`) | Tự viết (cấu hình) | Cấp khóa HS256, bộ ký token, bộ kiểm token |
| `PasswordConfig` | Tự viết (cấu hình) | Khai báo bean `BCryptPasswordEncoder` |
| `AuthUserDetailsService`, `AuthUserDetails` | Tự viết | Cầu nối: nạp tài khoản từ DB vào kiểu mà Spring Security hiểu |
| `AuthController`, `RegisterService`, `LoginService`, `TokenIssuer`, `RefreshTokenService`, `JwtUtils`, `UserRepository` | Tự viết | Logic nghiệp vụ |
| `GlobalExceptionHandler`, `ApiException`, `AuthErrors` | Tự viết | Đổi lỗi nghiệp vụ thành `ProblemDetail` |
| `FilterChainProxy` và 13 filter | Spring Security | Chạy trước controller |
| `DaoAuthenticationProvider`, `ProviderManager` | Spring Security | Kiểm tra mật khẩu (chỉ ở login) |
| `BCryptPasswordEncoder`, `NimbusJwtEncoder`, `NimbusJwtDecoder` | Spring Security | Băm mật khẩu, ký và kiểm JWT |

## 2. Điều quan trọng nhất cần nhớ

- Có **hai `AuthenticationManager` khác nhau**, không dính gì đến nhau:
  1. Cái toàn cục, chứa `DaoAuthenticationProvider`: Boot dựng khi thấy đúng một bean `UserDetailsService` và một bean `PasswordEncoder`
     (log khởi động: *Global AuthenticationManager configured with UserDetailsService bean with name authUserDetailsService*).
     **`LoginService` gọi nó bằng tay.**
  2. Cái nằm bên trong `oauth2ResourceServer`, chứa `JwtAuthenticationProvider`: **`BearerTokenAuthenticationFilter` gọi nó**
     cho các request có header `Authorization: Bearer ...`.
- **`register` và `login` đều là request ẩn danh** (anonymous). Không đoạn code nào đặt `Authentication` vào `SecurityContextHolder`,
  vì hai endpoint này chỉ **phát token**. Request kế tiếp mới được xác thực, bằng token qua đường Bearer.
- Spring Security **không bắt** lỗi của controller, và `GlobalExceptionHandler` **không thấy** lỗi của Security
  (lỗi Security xảy ra trong filter, trước `DispatcherServlet`).

## 3. Danh sách filter thật của `SecurityFilterChain` (từ log)

| # | Filter | Có mặt vì |
|---|---|---|
| 1 | `DisableEncodeUrlFilter` | mặc định |
| 2 | `WebAsyncManagerIntegrationFilter` | mặc định |
| 3 | `SecurityContextHolderFilter` | mặc định (cách lưu context chịu ảnh hưởng của `STATELESS`) |
| 4 | `HeaderWriterFilter` | mặc định |
| 5 | `LogoutFilter` | mặc định |
| 6 | `OAuth2ProtectedResourceMetadataFilter` | do `oauth2ResourceServer` |
| 7 | `BearerTokenAuthenticationFilter` | do `oauth2ResourceServer(jwt)` |
| 8 | `RequestCacheAwareFilter` | mặc định |
| 9 | `SecurityContextHolderAwareRequestFilter` | mặc định |
| 10 | `AnonymousAuthenticationFilter` | mặc định |
| 11 | `SessionManagementFilter` | mặc định |
| 12 | `ExceptionTranslationFilter` | mặc định |
| 13 | `AuthorizationFilter` | do `authorizeHttpRequests` |

Không có `CsrfFilter`: đã bị `csrf.disable()` loại bỏ.

## 4. Register

### 4.1 Sequence diagram

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant FCP as FilterChainProxy (Security)
    participant FL as Filter 1-12 (Security)
    participant AZ as AuthorizationFilter (Security)
    participant MVC as DispatcherServlet, Jackson, Validator
    participant Ctl as AuthController
    participant S as RegisterService
    participant Repo as UserRepository
    participant DB as PostgreSQL
    participant PE as BCryptPasswordEncoder
    participant TI as TokenIssuer
    participant JU as JwtUtils + JwtEncoder
    participant RT as RefreshTokenService
    participant EH as GlobalExceptionHandler

    C->>FCP: POST /api/v1/auth/register + JSON
    Note over FCP: Chon SecurityFilterChain (bean trong SecurityConfig). StrictHttpFirewall kiem tra URL.
    FCP->>FL: chay lan luot filter 1 den 12
    Note over FL: Khong co header Authorization nen BearerTokenAuthenticationFilter bo qua.<br/>AnonymousAuthenticationFilter dat nguoi dung anonymous.<br/>SecurityContextHolderFilter va HeaderWriterFilter ghi header o luot tra ve.
    FL->>AZ: tiep tuc
    AZ->>AZ: khop rule POST /api/v1/auth/register la permitAll
    AZ->>MVC: cho di qua
    MVC->>Ctl: register(RegisterRequest)
    Note over MVC: Jackson doc JSON thanh RegisterRequest. @Valid chay Hibernate Validator.
    alt body khong hop le
        MVC->>EH: MethodArgumentNotValidException
        EH-->>C: 400 VALIDATION_ERROR
    end
    Ctl->>S: register(request)
    Note over S,DB: Proxy @Transactional mo transaction
    S->>Repo: existsByEmail
    Repo->>DB: SELECT ... WHERE email = ? AND deleted_at IS NULL
    alt email da ton tai
        S-->>EH: ApiException 409
        EH-->>C: 409 EMAIL_ALREADY_EXISTS
    end
    S->>Repo: existsByUsernameCaseInsensitive
    alt username da ton tai
        S-->>EH: ApiException 409
        EH-->>C: 409 USERNAME_ALREADY_EXISTS
    end
    S->>PE: encode(password)
    PE-->>S: hash BCrypt
    S->>Repo: saveAndFlush(user)
    Repo->>DB: INSERT users
    alt hai request cung luc, DB tu choi
        DB-->>S: DataIntegrityViolationException
        S-->>EH: toDomainError thanh ApiException 409
        EH-->>C: 409
    end
    S->>TI: issueFor(userId, email)
    TI->>JU: generateAccessToken(userId, email)
    JU-->>TI: JWT HS256
    TI->>RT: issue(userId)
    RT->>DB: INSERT refresh_tokens (chi luu SHA-256)
    RT-->>TI: refresh token tho
    TI-->>S: AuthResponse
    Note over S,DB: Ket thuc binh thuong thi COMMIT. Co RuntimeException thi ROLLBACK.
    S-->>Ctl: AuthResponse
    Ctl-->>MVC: AuthResponse
    MVC-->>C: 201 + JSON (HeaderWriterFilter them Cache-Control no-store)
```

### 4.2 Activity diagram

```mermaid
flowchart TD
    A(["Client POST /api/v1/auth/register"])
    FW1["FilterChainProxy chọn SecurityFilterChain, kiểm tra URL"]:::sec
    F3["SecurityContextHolderFilter: context rỗng (STATELESS)"]:::sec
    F7["BearerTokenAuthenticationFilter: không có header Authorization nên bỏ qua"]:::sec
    F10["AnonymousAuthenticationFilter: đặt người dùng anonymous"]:::sec
    F13{"AuthorizationFilter: khớp rule permitAll?"}:::sec
    E401(["401/403 do Security, body rỗng"]):::sec
    D1["DispatcherServlet chọn AuthController.register"]:::fw
    D2["Jackson đọc JSON thành RegisterRequest"]:::fw
    D3{"@Valid hợp lệ?"}:::fw
    E400(["400 VALIDATION_ERROR (GlobalExceptionHandler)"]):::mine
    S0["RegisterService.register: proxy mở transaction"]:::fw
    S1{"email đã tồn tại?"}:::mine
    S2{"username đã tồn tại?"}:::mine
    E409(["409 EMAIL/USERNAME_ALREADY_EXISTS"]):::mine
    S3["PasswordEncoder.encode: BCrypt"]:::sec
    S4["UserRepository.saveAndFlush: INSERT users"]:::fw
    S5{"DB từ chối vì trùng?"}:::fw
    T1["JwtUtils.generateAccessToken: JwtEncoder ký HS256"]:::sec
    T2["RefreshTokenService.issue: SecureRandom, SHA-256, INSERT refresh_tokens"]:::mine
    S6["COMMIT transaction"]:::fw
    R(["201 Created: accessToken + refreshToken"]):::mine
    FW2["SecurityContextHolderFilter xóa context, HeaderWriterFilter đã thêm header"]:::sec

    A --> FW1 --> F3 --> F7 --> F10 --> F13
    F13 -- không --> E401
    F13 -- có --> D1 --> D2 --> D3
    D3 -- không --> E400
    D3 -- có --> S0 --> S1
    S1 -- có --> E409
    S1 -- không --> S2
    S2 -- có --> E409
    S2 -- không --> S3 --> S4 --> S5
    S5 -- có --> E409
    S5 -- không --> T1 --> T2 --> S6 --> R --> FW2

    classDef mine fill:#d1fae5,stroke:#059669,color:#064e3b;
    classDef sec fill:#dbeafe,stroke:#2563eb,color:#1e3a8a;
    classDef fw fill:#e5e7eb,stroke:#6b7280,color:#111827;
```

Lưu ý: nhánh "401/403 do Security" gần như không xảy ra với register, vì rule `permitAll` khớp. Nó chỉ xảy ra nếu client gửi
`Authorization: Bearer <token sai>`; khi đó `BearerTokenAuthenticationFilter` từ chối với 401 ngay ở filter số 7,
trước cả khi tới rule `permitAll`.

## 5. Luồng Spring Security chi tiết cho một request register, và mapping với code tự viết

Mỗi bước dưới đây ghi rõ: Spring làm gì, code nào của bạn tạo ra hoặc tham gia.

### Bước 0: Request vào `FilterChainProxy`

- **Spring làm gì:** Tomcat nhận request. Boot đăng ký một servlet filter tên `springSecurityFilterChain`, thực chất là
  `FilterChainProxy`. Nó duyệt các bean `SecurityFilterChain`, lấy bean đầu tiên có `matches(request) == true`, rồi chạy các filter của bean đó.
  Trước khi chạy, `StrictHttpFirewall` từ chối URL bất thường (chứa `//`, `;`, ký tự điều khiển). Log: `Securing POST /api/v1/auth/register`.
- **Code của bạn:** `SecurityConfig.securityFilterChain` là bean `SecurityFilterChain` duy nhất, và nó khớp mọi request.
  Mọi thứ trong bean đó (phần `http.csrf(...)`, `sessionManagement(...)`, `authorizeHttpRequests(...)`, `oauth2ResourceServer(...)`) quyết định
  danh sách 13 filter ở mục 3.

### Bước 1 đến 2: `DisableEncodeUrlFilter`, `WebAsyncManagerIntegrationFilter`

- **Spring làm gì:** ngăn session id bị gắn vào URL, và chuyển `SecurityContext` sang thread khác khi xử lý bất đồng bộ.
- **Code của bạn:** không có. Không ảnh hưởng đến register.

### Bước 3: `SecurityContextHolderFilter`

- **Spring làm gì:** nạp `SecurityContext` từ một `SecurityContextRepository` vào `SecurityContextHolder` (biến theo thread, như một giá trị gắn vào
  `context.Context` nhưng nằm trong thread-local). Cuối request nó xóa context.
- **Code của bạn:** dòng `.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))`.
  Nó đảm bảo Spring không tạo `HttpSession` và không đọc context từ session, nên mỗi request bắt đầu với context rỗng.

### Bước 4: `HeaderWriterFilter`

- **Spring làm gì:** thêm header bảo mật vào response ngay trước khi response được gửi: `Cache-Control: no-cache, no-store, max-age=0, must-revalidate`,
  `Pragma`, `Expires`, `X-Content-Type-Options: nosniff`, `X-Frame-Options: DENY`, `X-XSS-Protection: 0`.
- **Code của bạn:** không có (mặc định). Hệ quả có ích: response chứa token không bị trình duyệt hay proxy lưu vào cache.
- **Không có `CsrfFilter`:** dòng `.csrf(csrf -> csrf.disable())` đã loại nó. Lý do trong comment: token nằm ở header, không có cookie phiên để bị CSRF.

### Bước 5: `LogoutFilter`

- **Spring làm gì:** mặc định bắt `POST /logout` để xóa session.
- **Code của bạn:** không có. Endpoint `/api/v1/auth/logout` của bạn **không trùng** với `/logout` nên không bị filter này chặn.

### Bước 6 và 7: `OAuth2ProtectedResourceMetadataFilter`, `BearerTokenAuthenticationFilter`

- **Spring làm gì:**
  - Filter 6 phục vụ đường dẫn `/.well-known/oauth-protected-resource` (nằm trong header `WWW-Authenticate` khi trả 401).
  - Filter 7 dùng `BearerTokenResolver` tìm header `Authorization: Bearer ...`.
    - **Không có header** (trường hợp register bình thường): không làm gì, chuyển tiếp.
    - **Có header**: bọc token thành `BearerTokenAuthenticationToken`, đưa vào `ProviderManager` chứa `JwtAuthenticationProvider`;
      provider này gọi `JwtDecoder` kiểm chữ ký, hạn dùng, issuer. Hợp lệ thì lưu `JwtAuthenticationToken` vào `SecurityContext`.
      Không hợp lệ thì `BearerTokenAuthenticationEntryPoint` trả `401` kèm header `WWW-Authenticate`.
- **Code của bạn:**
  - Dòng `.oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))` trong `LegacySecurityConfig` là thứ **thêm hai filter này vào chuỗi**.
  - `JwtConfig.jwtDecoder` là bean mà `JwtAuthenticationProvider` tìm theo kiểu: HS256 + validator issuer; validator thời gian là mặc định.
  - `JwtConfig.jwtSecretKey` cấp khóa chung cho bộ ký và bộ kiểm.
- **Hệ quả cho register:** vì filter này chạy **trước** `AuthorizationFilter`, một token rác gửi tới `/register` vẫn bị 401, dù `/register` là `permitAll`.
  Frontend không nên gắn `Authorization` vào các endpoint public.

### Bước 8 và 9: `RequestCacheAwareFilter`, `SecurityContextHolderAwareRequestFilter`

- **Spring làm gì:** filter 8 dùng cho "lưu request rồi chuyển hướng sau khi đăng nhập" (không dùng ở API stateless). Filter 9 bọc request để
  `request.isUserInRole(...)` và `request.getUserPrincipal()` đọc từ `SecurityContext`.
- **Code của bạn:** không có.

### Bước 10: `AnonymousAuthenticationFilter`

- **Spring làm gì:** nếu `SecurityContext` chưa có `Authentication`, đặt một `AnonymousAuthenticationToken` (principal `anonymousUser`, quyền `ROLE_ANONYMOUS`).
  Log: `Set SecurityContextHolder to anonymous SecurityContext`.
- **Code của bạn:** không có. Đây là danh tính của request register: **ẩn danh**.

### Bước 11: `SessionManagementFilter`

- **Spring làm gì:** các tính năng chống session fixation, giới hạn số session đồng thời.
- **Code của bạn:** không có. Với `STATELESS` nó gần như không làm gì.

### Bước 12: `ExceptionTranslationFilter`

- **Spring làm gì:** bọc phần còn lại của chuỗi trong `try/catch`. Nếu `AuthorizationFilter` ném `AccessDeniedException`:
  - người dùng là anonymous thì gọi `AuthenticationEntryPoint` (ở đây là `BearerTokenAuthenticationEntryPoint`, 401);
  - người dùng đã xác thực thì gọi `AccessDeniedHandler` (403).
- **Code của bạn:** không có. Vì thế 401/403 của Security có **body rỗng**. Muốn trả `ProblemDetail` có `code` thì sau này phải cài `AuthenticationEntryPoint`
  và `AccessDeniedHandler` riêng. `GlobalExceptionHandler` không xử lý được chúng.

### Bước 13: `AuthorizationFilter`

- **Spring làm gì:** hỏi `RequestMatcherDelegatingAuthorizationManager` xem `Authentication` hiện tại có được phép gọi request này không.
  Các rule được duyệt **từ trên xuống, khớp đầu tiên thì dừng**.
- **Code của bạn:** toàn bộ khối `authorizeHttpRequests`:

  | Thứ tự | Rule trong `LegacySecurityConfig` | Với `POST /api/v1/auth/register` |
  |---|---|---|
  | 1 | `requestMatchers(POST, PUBLIC_POST_ENDPOINTS).permitAll()` | **Khớp** nên được phép, chuyển tiếp |
  | 2 | `requestMatchers("/error").permitAll()` | không xét tới |
  | 3 | `anyRequest().authenticated()` | không xét tới |

  Mảng `PUBLIC_POST_ENDPOINTS` là thứ khiến register và login **không cần token**.

### Ra khỏi Spring Security: Spring MVC lo phần còn lại

Từ đây không còn là Spring Security.

| Bước | Thành phần | Tự viết hay có sẵn |
|---|---|---|
| `DispatcherServlet` chọn handler | Spring MVC | có sẵn |
| Jackson đọc JSON thành `RegisterRequest` | Spring MVC + Jackson | có sẵn, `RegisterRequest` tự viết |
| `@Valid` chạy Hibernate Validator | Bean Validation | có sẵn, các luật tự viết trong `RegisterRequest` và `AuthValidation` |
| `AuthController.register` gọi service | Tự viết | |
| `@Transactional` mở và đóng transaction | Spring AOP proxy | có sẵn |
| `UserRepository` | Spring Data JPA | interface tự viết |

### Bước nghiệp vụ dùng lại các mảnh của Spring Security

1. **`passwordEncoder.encode(...)` trong `RegisterService`:** gọi bean `BCryptPasswordEncoder`. Bean do bạn khai báo ở `PasswordConfig`,
   lớp là của Spring Security. Đây là phần **duy nhất** của "Spring Security xác thực" mà register dùng.
2. **`JwtUtils.generateAccessToken(...)` qua `TokenIssuer`:** gọi bean `JwtEncoder` (`NimbusJwtEncoder`) do bạn khai báo ở `JwtConfig`.
   `JwtUtils` tự viết (dựng claims), còn việc ký HS256 do thư viện làm.
3. Register **không** gọi `AuthenticationManager`, `UserDetailsService` hay `SecurityContext`: người dùng chưa đăng nhập, chỉ nhận token.

### Đường về

`HeaderWriterFilter` ghi header lúc response bắt đầu được gửi. `SecurityContextHolderFilter` xóa context trong `finally`, nên thread trả về pool
mà không giữ lại danh tính nào.

## 6. Login

### 6.1 Sequence diagram

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant FCP as FilterChainProxy + 13 filter (Security)
    participant Ctl as AuthController
    participant S as LoginService
    participant AM as AuthenticationManager (ProviderManager)
    participant DAO as DaoAuthenticationProvider (Security)
    participant UDS as AuthUserDetailsService
    participant Repo as UserRepository
    participant DB as PostgreSQL
    participant PE as BCryptPasswordEncoder
    participant TI as TokenIssuer
    participant EH as GlobalExceptionHandler

    C->>FCP: POST /api/v1/auth/login + JSON
    Note over FCP: Giong register: anonymous, rule permitAll khop, cho di qua
    FCP->>Ctl: login(LoginRequest) sau Jackson va @Valid
    Ctl->>S: login(request)
    Note over S,DB: Proxy @Transactional mo transaction
    alt mat khau dai hon 72 byte
        S-->>EH: AuthErrors.invalidCredentials
        EH-->>C: 401 INVALID_CREDENTIALS
    end
    S->>AM: authenticate(UsernamePasswordAuthenticationToken.unauthenticated(identifier, password))
    AM->>DAO: authenticate(token)
    DAO->>UDS: loadUserByUsername(identifier)
    Note over UDS: Co dau @ thi tra theo email, nguoc lai tra theo username
    UDS->>Repo: findByEmail hoac findByUsernameCaseInsensitive
    Repo->>DB: SELECT ... WHERE ... AND deleted_at IS NULL
    alt khong co tai khoan
        UDS-->>DAO: UsernameNotFoundException
        DAO->>PE: matches(password, hash gia) de thoi gian khong lo tai khoan co ton tai khong
        DAO-->>AM: BadCredentialsException
        AM-->>S: BadCredentialsException
        S-->>EH: AuthErrors.invalidCredentials
        EH-->>C: 401 INVALID_CREDENTIALS
    end
    UDS-->>DAO: AuthUserDetails (id, email, hash, role, locked)
    DAO->>DAO: preAuthenticationChecks: moi co mac dinh la true nen bo qua
    DAO->>PE: matches(password, userDetails.getPassword())
    alt sai mat khau
        DAO-->>S: BadCredentialsException
        S-->>EH: AuthErrors.invalidCredentials
        EH-->>C: 401 INVALID_CREDENTIALS
    end
    DAO-->>AM: Authentication da xac thuc, principal la AuthUserDetails
    AM-->>S: Authentication
    alt user.locked() la true
        S-->>EH: AuthErrors.accountLocked
        EH-->>C: 403 ACCOUNT_LOCKED
    end
    S->>TI: issueFor(id, email)
    Note over TI: Nhu register: JWT roi INSERT refresh_tokens
    TI-->>S: AuthResponse
    S-->>Ctl: AuthResponse
    Ctl-->>C: 200 + JSON
```

### 6.2 Activity diagram

```mermaid
flowchart TD
    A(["Client POST /api/v1/auth/login"])
    FW["13 filter Security: anonymous, rule permitAll khớp, cho đi qua"]:::sec
    D3{"@Valid hợp lệ?"}:::fw
    E400(["400 VALIDATION_ERROR"]):::mine
    L0["LoginService.login: proxy mở transaction"]:::fw
    L1{"mật khẩu quá 72 byte?"}:::mine
    E401(["401 INVALID_CREDENTIALS"]):::mine
    L2["AuthenticationManager.authenticate với token chưa xác thực"]:::sec
    L3["DaoAuthenticationProvider gọi AuthUserDetailsService.loadUserByUsername"]:::sec
    L4{"identifier chứa @?"}:::mine
    L5["UserRepository.findByEmail"]:::fw
    L6["UserRepository.findByUsernameCaseInsensitive"]:::fw
    L7{"tìm thấy tài khoản?"}:::mine
    L8["mitigateAgainstTimingAttack: BCrypt với hash giả, ném BadCredentialsException"]:::sec
    L9["preAuthenticationChecks: locked, enabled, expired mặc định true"]:::sec
    L10{"PasswordEncoder.matches đúng?"}:::sec
    L11{"user.locked()?"}:::mine
    E403(["403 ACCOUNT_LOCKED"]):::mine
    L12["TokenIssuer.issueFor: JWT + INSERT refresh_tokens"]:::mine
    L13["COMMIT transaction"]:::fw
    R(["200 OK: accessToken + refreshToken"]):::mine

    A --> FW --> D3
    D3 -- không --> E400
    D3 -- có --> L0 --> L1
    L1 -- có --> E401
    L1 -- không --> L2 --> L3 --> L4
    L4 -- có --> L5 --> L7
    L4 -- không --> L6 --> L7
    L7 -- không --> L8 --> E401
    L7 -- có --> L9 --> L10
    L10 -- sai --> E401
    L10 -- đúng --> L11
    L11 -- có --> E403
    L11 -- không --> L12 --> L13 --> R

    classDef mine fill:#d1fae5,stroke:#059669,color:#064e3b;
    classDef sec fill:#dbeafe,stroke:#2563eb,color:#1e3a8a;
    classDef fw fill:#e5e7eb,stroke:#6b7280,color:#111827;
```

### 6.3 Phần Spring Security riêng của login: bên trong `AuthenticationManager.authenticate`

Qua 13 filter, login đi giống hệt register (bước 0 đến 13 ở mục 5). Phần khác nằm trong `LoginService`:

| Bước | Spring Security làm gì | Code tự viết liên quan |
|---|---|---|
| a | `LoginService` tạo `UsernamePasswordAuthenticationToken.unauthenticated(identifier, password)` rồi gọi `authenticationManager.authenticate(...)`. `ProviderManager` lần lượt hỏi các provider `supports(...)`; `DaoAuthenticationProvider` nhận. | `LoginService` (gọi), `SecurityConfig.authenticationManager` (khai báo bean trả về `AuthenticationManager` của Boot) |
| b | `DaoAuthenticationProvider.retrieveUser` gọi `UserDetailsService.loadUserByUsername(identifier)`. Tham số tên "username" nhưng thực tế là chuỗi người dùng gõ. | `AuthUserDetailsService`: có `@` tra theo email, ngược lại tra theo username không phân biệt hoa thường, qua `UserRepository` |
| c | Không tìm thấy: provider bắt `UsernameNotFoundException`, chạy một lần so sánh BCrypt với hash giả (chống dò thời gian), rồi ném `BadCredentialsException` (che giấu nguyên nhân). | `AuthUserDetailsService` ném `UsernameNotFoundException`; `LoginService` bắt `BadCredentialsException` và đổi sang `AuthErrors.invalidCredentials()` |
| d | `preAuthenticationChecks` kiểm `isAccountNonLocked`, `isEnabled`, `isAccountNonExpired`. | `AuthUserDetails` **cố ý không ghi đè** nên chúng mặc định `true`. Lý do: nếu trả `false` thì Spring từ chối **trước khi kiểm mật khẩu**, làm lộ tài khoản bị khóa cho người chỉ biết username. |
| e | `additionalAuthenticationChecks` gọi `passwordEncoder.matches(mật khẩu gõ vào, userDetails.getPassword())`. Sai thì `BadCredentialsException`. | `PasswordConfig` (bean BCrypt); `AuthUserDetails.getPassword()` trả `passwordHash` |
| f | `postAuthenticationChecks` kiểm `isCredentialsNonExpired` (mặc định `true`). | Không có |
| g | `createSuccessAuthentication` tạo `UsernamePasswordAuthenticationToken.authenticated(principal = AuthUserDetails, ..., authorities = [ROLE_USER])`. `ProviderManager` xóa mật khẩu gõ vào khỏi token trả về. | `AuthUserDetails.getAuthorities()` trả `ROLE_<role>` (hiện chưa được dùng, vì access token không có role) |
| h | Quay về `LoginService`: ép kiểu principal về `AuthUserDetails`, kiểm `user.locked()` (sau khi mật khẩu đã đúng), rồi gọi `tokenIssuer.issueFor(user.id(), user.email())`. | `LoginService`, `AuthUserDetails` (có `id` và `email` mà `User` chuẩn của Spring không có chỗ chứa) |

Điều đáng chú ý: `LoginService` **không** gọi `SecurityContextHolder.getContext().setAuthentication(...)`. Kết quả xác thực chỉ dùng để lấy `id` và `email`,
rồi bị bỏ đi. Request vẫn ẩn danh từ đầu đến cuối.

## 7. Sau khi có token: request được bảo vệ khác register thế nào

Khi client gửi `Authorization: Bearer <accessToken>` tới một endpoint cần xác thực (ví dụ `/me` sau này), **chỉ bước 7 và 13 khác**:

| Bước | Register (không token) | Endpoint được bảo vệ (có token hợp lệ) |
|---|---|---|
| 7 `BearerTokenAuthenticationFilter` | bỏ qua | giải mã bằng bean `JwtDecoder` (`JwtConfig`), lưu `JwtAuthenticationToken` vào `SecurityContext` |
| 10 `AnonymousAuthenticationFilter` | đặt anonymous | bỏ qua vì đã có `Authentication` |
| 13 `AuthorizationFilter` | khớp rule `permitAll` | rơi vào `anyRequest().authenticated()`, cần `Authentication` không phải anonymous |
| Trong controller | | `@AuthenticationPrincipal Jwt jwt` lấy `jwt.getSubject()` là userId |

Token sai, hết hạn hoặc thiếu thì dừng ở filter 7 hoặc 13 với `401` và body rỗng (xem bước 12).

## 8. Điểm cần nhớ khi review

- `AuthUserDetails.getAuthorities()` trả `ROLE_USER` nhưng access token không mang role, và quyền admin dự kiến đọc từ DB.
  Nếu không dùng quyền từ `AuthUserDetails`, có thể bỏ để đơn giản.
- 401/403 do Security vẫn trả body rỗng, chưa theo `ProblemDetail`.
- Chưa có CORS: preflight `OPTIONS` từ frontend khác origin sẽ bị `AuthorizationFilter` từ chối với 401.
- Chưa chống dò mật khẩu (rate limit), dự kiến v0.3 cùng Redis.
- `docs/api/auth-api.md` và `CLAUDE.md` còn nhắc claim `roles` và tên module `auth`.

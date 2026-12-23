# Luồng xử lý `register` và `login`: sequence, activity và Spring Security

Cập nhật lần cuối: 2026-12-23. File ghi chú cá nhân (tiếng Việt, tên lớp giữ tiếng Anh).
Hợp đồng API chính thức: [docs/api/API_REFERENCE.md](../api/API_REFERENCE.md) (các mục `POST /api/v1/auth/register` và `POST /api/v1/auth/login`).

Nội dung đã được đối chiếu với source hiện tại (2026-12-23). Danh sách filter mặc định ở mục 3 là danh sách in ra từ log
`logging.level.org.springframework.security=DEBUG` ở thời điểm viết ban đầu; chuỗi hiện tại có thêm `CorsFilter`, `RateLimitFilter` và `AccountStateFilter` (số filter chính xác chưa chạy lại để kiểm: Unverified).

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
| `AuthController`, `RegisterService`, `LoginService`, `RefreshService`, `LogoutService`, `ProfileService`, `ChangePasswordService`, `PasswordResetService`, `TokenIssuer`, `RefreshTokenService`, `JwtUtils`, `UserRepository` | Tự viết | Logic nghiệp vụ |
| `ApiExceptionHandler`, `FrameworkExceptionHandler`, `ApiException` (`shared.error`), `AuthErrors` | Tự viết | Đổi lỗi nghiệp vụ thành `ProblemDetail` |
| `RateLimitFilter`, `AccountStateFilter`, `ProblemAccessDeniedHandler` (`shared/security`) | Tự viết | Giới hạn tần suất login/register/forgot/reset; kiểm tra tài khoản và `ver` của access token ở mỗi request; trả `403 ACCESS_DENIED` dạng Problem Details |
| `FilterChainProxy` và các filter mặc định | Spring Security | Chạy trước controller |
| `DaoAuthenticationProvider`, `ProviderManager` | Spring Security | Kiểm tra mật khẩu (chỉ ở login) |
| `BCryptPasswordEncoder`, `NimbusJwtEncoder`, `NimbusJwtDecoder` | Spring Security | Băm mật khẩu, ký và kiểm JWT |

## 2. Điều quan trọng nhất cần nhớ

- Có **hai `AuthenticationManager` khác nhau**, không dính gì đến nhau:
  1. Cái toàn cục, chứa `DaoAuthenticationProvider`: Boot dựng khi thấy đúng một bean `UserDetailsService` và một bean `PasswordEncoder`
     (log khởi động: *Global AuthenticationManager configured with UserDetailsService bean with name authUserDetailsService*).
     **`LoginService` gọi nó bằng tay.**
  2. Cái nằm bên trong `oauth2ResourceServer`, chứa `JwtAuthenticationProvider`: **`BearerTokenAuthenticationFilter` gọi nó**
     cho các request có header `Authorization: Bearer ...`.
- **`register` và `login` đều là request ẩn danh** (anonymous). Không đoạn code nào đặt `Authentication` vào `SecurityContextHolder`.
  Register chỉ tạo tài khoản và trả `ProfileResponse` (không phát token); login mới **phát token**. Request kế tiếp mới được xác thực, bằng token qua đường Bearer.
- Spring Security **không bắt** lỗi của controller, và `ApiExceptionHandler` **không thấy** lỗi của Security
  (lỗi Security xảy ra trong filter, trước `DispatcherServlet`).
  Ngoại lệ: `RateLimitFilter` (429 `RATE_LIMIT_EXCEEDED`) và `AccountStateFilter` (401 `TOKEN_REVOKED` / `ACCOUNT_LOCKED`) tự ghi body Problem Details trong filter,
  và `ProblemAccessDeniedHandler` trả `403 ACCESS_DENIED` có body.

## 3. Danh sách filter mặc định của `SecurityFilterChain` (từ log lúc viết ban đầu)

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

Các filter thêm vào sau khi bảng trên được ghi: `CorsFilter` (do `.cors(...)`, origin cho phép lấy từ `app.cors.allowed-origins`),
`RateLimitFilter` (đặt trước `BearerTokenAuthenticationFilter`, để lượt thử được đếm kể cả khi token sai) và
`AccountStateFilter` (đặt ngay sau `BearerTokenAuthenticationFilter`, bỏ qua các `POST` public của `/api/v1/auth`).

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
    participant EH as ApiExceptionHandler

    C->>FCP: POST /api/v1/auth/register + JSON
    Note over FCP: Chon SecurityFilterChain (bean trong SecurityConfig). StrictHttpFirewall kiem tra URL.
    FCP->>FL: chay lan luot cac filter (RateLimitFilter dem luot goi, qua 5 lan/phut/IP+username hoac 60 lan/phut/IP thi 429 RATE_LIMIT_EXCEEDED)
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
    Note over S,DB: Ket thuc binh thuong thi COMMIT. Co RuntimeException thi ROLLBACK.
    S-->>Ctl: ProfileResponse (khong co token)
    Ctl-->>MVC: ProfileResponse
    MVC-->>C: 201 + JSON (HeaderWriterFilter them Cache-Control no-store)
```

### 4.2 Activity diagram

```mermaid
flowchart TD
    A(["Client POST /api/v1/auth/register"])
    FW1["FilterChainProxy chọn SecurityFilterChain, kiểm tra URL; RateLimitFilter đếm lượt (quá giới hạn: 429 RATE_LIMIT_EXCEEDED)"]:::sec
    F3["SecurityContextHolderFilter: context rỗng (STATELESS)"]:::sec
    F7["BearerTokenAuthenticationFilter: không có header Authorization nên bỏ qua"]:::sec
    F10["AnonymousAuthenticationFilter: đặt người dùng anonymous"]:::sec
    F13{"AuthorizationFilter: khớp rule permitAll?"}:::sec
    E401(["401 do Security (body rỗng) hoặc 403 ACCESS_DENIED (Problem Details)"]):::sec
    D1["DispatcherServlet chọn AuthController.register"]:::fw
    D2["Jackson đọc JSON thành RegisterRequest"]:::fw
    D3{"@Valid hợp lệ?"}:::fw
    E400(["400 VALIDATION_ERROR (ApiExceptionHandler)"]):::mine
    S0["RegisterService.register: proxy mở transaction"]:::fw
    S1{"email đã tồn tại?"}:::mine
    S2{"username đã tồn tại?"}:::mine
    E409(["409 EMAIL/USERNAME_ALREADY_EXISTS"]):::mine
    S3["PasswordEncoder.encode: BCrypt"]:::sec
    S4["UserRepository.saveAndFlush: INSERT users"]:::fw
    S5{"DB từ chối vì trùng?"}:::fw
    S6["COMMIT transaction"]:::fw
    R(["201 Created: ProfileResponse, không có token"]):::mine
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
    S5 -- không --> S6 --> R --> FW2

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
  - Dòng `.oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))` trong `SecurityConfig` (nay có thêm `jwtAuthenticationConverter` để đọc claim `roles` và quyền RBAC) là thứ **thêm hai filter này vào chuỗi**.
  - `JwtConfig.jwtDecoder` là bean mà `JwtAuthenticationProvider` tìm theo kiểu: HS256 + validator issuer; validator thời gian là mặc định.
  - Sau filter 7, `AccountStateFilter` đọc tài khoản từ DB và từ chối token có `ver` khác `users.auth_version` (401 `TOKEN_REVOKED`) hoặc tài khoản bị khóa (401 `ACCOUNT_LOCKED`).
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
- **Code của bạn:** `ProblemAccessDeniedHandler` được cài làm `AccessDeniedHandler`, nên 403 trả `ProblemDetail` với `code: ACCESS_DENIED`.
  `AuthenticationEntryPoint` vẫn là mặc định của Bearer, nên 401 do Security (thiếu/sai/hết hạn token) vẫn có **body rỗng**.
  `ApiExceptionHandler` không xử lý được các lỗi này.

### Bước 13: `AuthorizationFilter`

- **Spring làm gì:** hỏi `RequestMatcherDelegatingAuthorizationManager` xem `Authentication` hiện tại có được phép gọi request này không.
  Các rule được duyệt **từ trên xuống, khớp đầu tiên thì dừng**.
- **Code của bạn:** toàn bộ khối `authorizeHttpRequests`:

  | Thứ tự | Rule trong `SecurityConfig` (rút gọn) | Với `POST /api/v1/auth/register` |
  |---|---|---|
  | 1 | `requestMatchers(POST, PUBLIC_POST_ENDPOINTS).permitAll()` | **Khớp** nên được phép, chuyển tiếp |
  | 2 | `GET` tài liệu API (`/swagger-ui/**`, `/v3/api-docs/**`) và `GET` catalog public (`/api/v1/courses`, `/api/v1/courses/{slug}`, `/api/v1/categories`): `permitAll()` | không xét tới |
  | 3 | `requestMatchers("/error").permitAll()` | không xét tới |
  | 4 | `requestMatchers("/api/v1/admin/**").hasRole("ADMIN")` | không xét tới |
  | 5 | `anyRequest().authenticated()` | không xét tới |

  Mảng `PUBLIC_POST_ENDPOINTS` (register, login, refresh, logout, forgot-password, reset-password) là thứ khiến các endpoint này **không cần token**.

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
2. Register **không** phát token: `RegisterService` trả `ProfileResponse` và không gọi `TokenIssuer`, `JwtUtils`, `RefreshTokenService`.
   Việc ký JWT (`JwtUtils` dựng claims `sub`, `email`, `roles`, `ver`; `JwtEncoder` ký HS256) chỉ xảy ra ở login và refresh.
3. Register **không** gọi `AuthenticationManager`, `UserDetailsService` hay `SecurityContext`: người dùng chưa đăng nhập, phải gọi `/login` sau đó.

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
    participant EH as ApiExceptionHandler

    C->>FCP: POST /api/v1/auth/login + JSON
    Note over FCP: Giong register: RateLimitFilter dem luot (qua gioi han: 429 RATE_LIMIT_EXCEEDED), anonymous, rule permitAll khop, cho di qua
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
    S->>Repo: lockById(userId): khoa dong tai khoan (FOR NO KEY UPDATE) va doc lai
    Note over S: Vua bi khoa thi 403 ACCOUNT_LOCKED, mat khau vua doi (auth_version khac) thi 401
    S->>TI: issueFor(id, email, role, authVersion)
    Note over TI: JWT (claims sub, email, roles, ver) roi INSERT refresh_tokens (moi lan login mot refresh token)
    TI-->>S: AuthResponse
    S-->>Ctl: AuthResponse
    Ctl-->>C: 200 + JSON
```

### 6.2 Activity diagram

```mermaid
flowchart TD
    A(["Client POST /api/v1/auth/login"])
    FW["Các filter Security: RateLimitFilter (429 nếu quá giới hạn), anonymous, rule permitAll khớp, cho đi qua"]:::sec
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
    L12["Khóa dòng tài khoản, đọc lại (khóa/đổi mật khẩu vừa xảy ra thì từ chối); TokenIssuer.issueFor: JWT + INSERT refresh_tokens"]:::mine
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
| g | `createSuccessAuthentication` tạo `UsernamePasswordAuthenticationToken.authenticated(principal = AuthUserDetails, ..., authorities = [ROLE_<role>])`. `ProviderManager` xóa mật khẩu gõ vào khỏi token trả về. | `AuthUserDetails.getAuthorities()` trả `ROLE_<role>` (không được đặt vào `SecurityContext` ở login; quyền của các request sau lấy từ claim `roles` trong access token) |
| h | Quay về `LoginService`: ép kiểu principal về `AuthUserDetails`, kiểm `user.locked()` (sau khi mật khẩu đã đúng), khóa dòng tài khoản và đọc lại (tài khoản bị khóa, bị xóa hoặc đổi mật khẩu trong lúc đang kiểm thì từ chối), rồi gọi `tokenIssuer.issueFor(user.id(), user.email(), user.role(), user.authVersion())`: access token mang `sub`, `email`, `roles`, `ver`. | `LoginService`, `AuthUserDetails` (có `id`, `email`, `role`, `authVersion` mà `User` chuẩn của Spring không có chỗ chứa) |

Điều đáng chú ý: `LoginService` **không** gọi `SecurityContextHolder.getContext().setAuthentication(...)`. Kết quả xác thực chỉ dùng để lấy `id`, `email`, `role` và `authVersion`,
rồi bị bỏ đi. Request vẫn ẩn danh từ đầu đến cuối.

## 7. Sau khi có token: request được bảo vệ khác register thế nào

Khi client gửi `Authorization: Bearer <accessToken>` tới một endpoint cần xác thực (ví dụ `GET /api/v1/auth/me`), **bước 7 và 13 khác, và có thêm `AccountStateFilter`**:

| Bước | Register (không token) | Endpoint được bảo vệ (có token hợp lệ) |
|---|---|---|
| 7 `BearerTokenAuthenticationFilter` | bỏ qua | giải mã bằng bean `JwtDecoder` (`JwtConfig`), lưu `JwtAuthenticationToken` vào `SecurityContext`; `JwtPermissionAuthoritiesConverter` biến claim `roles` thành authority `ROLE_<role>` và các permission nền tảng |
| Sau 7: `AccountStateFilter` | bỏ qua (`POST` public của `/auth`) | đọc tài khoản từ DB: thiếu/đã xóa hoặc `ver` khác `users.auth_version` thì 401 `TOKEN_REVOKED`; tài khoản khóa thì 401 `ACCOUNT_LOCKED` |
| 10 `AnonymousAuthenticationFilter` | đặt anonymous | bỏ qua vì đã có `Authentication` |
| 13 `AuthorizationFilter` | khớp rule `permitAll` | rơi vào `anyRequest().authenticated()` (riêng `/api/v1/admin/**` cần `hasRole("ADMIN")`), cần `Authentication` không phải anonymous; `@PreAuthorize` có thể trả 403 `ACCESS_DENIED` |
| Trong controller | | `@AuthenticationPrincipal Jwt jwt` lấy `jwt.getSubject()` là userId |

Token sai, hết hạn hoặc thiếu thì dừng ở filter 7 hoặc 13 với `401` và body rỗng (xem bước 12). Token hợp lệ về chữ ký nhưng bị thu hồi (đổi mật khẩu, reset mật khẩu, admin khóa tài khoản làm tăng `auth_version`) bị `AccountStateFilter` chặn với 401 có `code`.

## 8. Điểm cần nhớ khi review

- `AuthUserDetails.getAuthorities()` trả `ROLE_<role>`; chỉ dùng trong lúc xác thực mật khẩu ở login. Quyền của request sau đó lấy từ claim `roles` của access token (RBAC chi tiết: `JwtPermissionAuthoritiesConverter`).
- 401 do Security (thiếu/sai/hết hạn token) vẫn trả body rỗng. 403 từ `@PreAuthorize` có body `ACCESS_DENIED`. 401 `TOKEN_REVOKED`/`ACCOUNT_LOCKED` và 429 `RATE_LIMIT_EXCEEDED` do filter tự ghi Problem Details.
- CORS đã cấu hình (`corsConfigurationSource`, origin từ `app.cors.allowed-origins`, mặc định `http://localhost:5173`).
- Rate limit trong bộ nhớ của một instance (`KeyedRateLimiter`): login, register, forgot-password, reset-password (5 lần/phút theo IP + identity, 60 lần/phút theo IP); đổi mật khẩu 5 lần/phút theo user. Chạy nhiều instance cần kho dùng chung.
- Logout chỉ thu hồi một refresh token; access token vẫn sống đến khi hết hạn. Web client xóa phiên trên trình duyệt trước, rồi mới gọi server (chờ tối đa 3 giây, lỗi bị bỏ qua), nên server treo không giữ tab ở trạng thái đăng nhập. Đổi mật khẩu, reset mật khẩu và admin khóa tài khoản tăng `auth_version` nên access token cũ bị từ chối ngay.
- Chữ ký `JwtUtils.generateAccessToken` nhận `(userId, email, roles, authVersion)`.

## 9. Các luồng auth khác (tóm tắt)

| Endpoint | Luồng chính | Lỗi chính |
|---|---|---|
| `POST /auth/refresh` | Băm SHA-256 token, tìm chủ token rồi khóa dòng tài khoản trước khi đọc token; token đã thu hồi thì 401, và **chỉ khi** lý do thu hồi là `ROTATED` (hoặc chưa ghi lý do, dữ liệu trước V24) mới coi là tái sử dụng và thu hồi mọi refresh token của user; hết hạn hoặc tài khoản đã xóa thì 401; tài khoản khóa thì 403; thu hồi token cũ (lý do `ROTATED`) bằng UPDATE có điều kiện rồi phát cặp token mới (xoay vòng) | 401 `INVALID_REFRESH_TOKEN`, 403 `ACCOUNT_LOCKED` |
| `POST /auth/logout` | Khóa dòng tài khoản của chủ token, thu hồi refresh token đó (lý do `LOGOUT`), luôn trả 204 | 400 `VALIDATION_ERROR` |
| `GET /auth/me` | Đọc hồ sơ theo `sub` của JWT | 401 `TOKEN_REVOKED`/`ACCOUNT_LOCKED`, 404 `USER_NOT_FOUND` |
| `PUT /auth/me/password` | Khóa dòng tài khoản, kiểm mật khẩu hiện tại, thay hash, thu hồi mọi refresh token, vô hiệu token reset còn hiệu lực, tăng `auth_version`; 204; phải đăng nhập lại | 400 `SAME_PASSWORD`, 401 `INVALID_CREDENTIALS`, 403 `ACCOUNT_LOCKED`, 429 `RATE_LIMIT_EXCEEDED` |
| `POST /auth/forgot-password` | Luôn 202 với request hợp lệ; nếu email tồn tại và tài khoản không khóa thì tạo token reset 30 phút (lưu SHA-256), gửi thư sau khi commit (3 lần thử, lỗi bị nuốt); bộ gửi thư hiện chỉ ghi log (Unverified: chưa có adapter SMTP) | 400, 429 |
| `POST /auth/reset-password` | Dùng token một lần, đổi mật khẩu, vô hiệu các token reset khác, thu hồi refresh token, tăng `auth_version`; không tự đăng nhập; 204. Admin khóa tài khoản đã vô hiệu token reset, nên link cũ của tài khoản bị khóa nhận 400 | 400 `INVALID_RESET_TOKEN`, 403 `ACCOUNT_LOCKED` (chỉ khi token còn hiệu lực mà tài khoản đang khóa), 429 |

# Endpoint `POST /api/v1/auth/register`: tiến độ và sơ đồ luồng

Cập nhật lần cuối: 2026-10-10. File ghi chú cá nhân để theo dõi (viết bằng tiếng Việt, tên lớp giữ nguyên tiếng Anh).
Hợp đồng API chính thức nằm ở [docs/api/auth-api.md](../api/auth-api.md) (mục 5.1).

Mermaid hiển thị trên GitHub, hoặc trong VS Code với extension hỗ trợ Mermaid.

## 1. Tiến độ

Quy ước: `[x]` đã có, `[ ]` chưa có.

### Nền tảng (đã làm)

- [x] Dependency Flyway, PostgreSQL, Validation, Security trong `pom.xml`
- [x] `application.yaml`: datasource và `app.jwt.*` (đọc từ biến môi trường)
- [x] SQL bảng `users`, `refresh_tokens` (xem cảnh báo bên dưới)
- [x] `JwtProperties`, `JwtConfig`, `JwtUtils` (`generateAccessToken(userId, email)`), `ClockConfig`
- [x] `LegacySecurityConfig`: `POST /api/v1/auth/register` là public, stateless, tắt CSRF
- [x] `PasswordConfig` (BCrypt), đặt ở `pkg/config`
- [x] `UserEntity` (id UUIDv7, `@SQLRestriction` xóa mềm), `PlatformRole`, `AccountStatus`

### Còn phải làm cho register

| # | Việc | Vị trí | Trạng thái |
|---|---|---|---|
| 1 | Sửa tên file migration cho Flyway nhận ra | `db/migration` | [ ] |
| 2 | `RefreshTokenEntity` | `user/model` | [ ] |
| 3 | `UserRepository`, `RefreshTokenRepository` | `user/repository` | [ ] |
| 4 | `AuthValidation`, `RegisterRequest`, `AuthResponse` | `user/dto` | [ ] |
| 5 | `ApiException`, `GlobalExceptionHandler` | `pkg/exception` | [ ] |
| 6 | `AuthErrors` | `user/service` | [ ] |
| 7 | `RefreshTokenService` (sinh token, lưu SHA-256) | `user/service` | [ ] |
| 8 | `TokenIssuer` (ghép access và refresh token) | `user/service` | [ ] |
| 9 | `RegisterService` | `user/service` | [ ] |
| 10 | `AuthController` (`POST /register`) | `user/controller` | [ ] |
| 11 | Test: `JwtUtilsTest` (file đang rỗng), `RegisterServiceTest` | `src/test` | [ ] |
| 12 | Chạy thử: Postgres, biến môi trường, gọi bằng Postman hoặc file `.http` | | [ ] |

### Cảnh báo cần xử lý trước

Hai file migration hiện đặt tên `0001_create_user.up.sql` và `0001_create_user.down.sql`. Đó là kiểu đặt tên của golang-migrate (`flowboard`). **Flyway chỉ nhận** `V<số>__<mô tả>.sql`, ví dụ `V1__create_user_tables.sql`, và không dùng file `.down.sql`. Nếu không đổi tên, Flyway bỏ qua hai file này và **bảng `users` không được tạo**.

## 2. Sequence diagram

Tên trong ngoặc cho biết trạng thái: `(done)` đã có code, `(todo)` chưa viết.

```mermaid
sequenceDiagram
    participant C as Client
    participant SEC as SecurityFilterChain (done)
    participant Ctl as AuthController (todo)
    participant S as RegisterService (todo)
    participant DB as PostgreSQL
    participant PE as PasswordEncoder (done)
    participant T as TokenIssuer (todo)
    participant J as JwtUtils (done)
    participant R as RefreshTokenService (todo)

    C->>SEC: POST /api/v1/auth/register
    Note over SEC: permitAll, không cần token
    SEC->>Ctl: chuyển request
    Ctl->>Ctl: @Valid kiểm tra body
    alt body không hợp lệ
        Ctl-->>C: 400 VALIDATION_ERROR
    end
    Ctl->>S: register(request)
    Note over S,DB: Một transaction, lỗi thì rollback toàn bộ
    S->>DB: email đã dùng? (so khớp chính xác)
    alt email đã tồn tại
        S-->>C: 409 EMAIL_ALREADY_EXISTS
    end
    S->>DB: username đã dùng? (không phân biệt hoa thường)
    alt username đã tồn tại
        S-->>C: 409 USERNAME_ALREADY_EXISTS
    end
    S->>PE: encode(password)
    PE-->>S: BCrypt hash
    S->>DB: INSERT users (role USER, status ACTIVE)
    alt hai request cùng lúc, DB từ chối vì trùng
        DB-->>S: lỗi vi phạm ràng buộc duy nhất
        S-->>C: 409 tương ứng
    end
    S->>T: issueFor(user)
    T->>J: generateAccessToken(userId, email)
    J-->>T: access token (JWT)
    T->>R: issue(user)
    R->>DB: INSERT refresh_tokens (chỉ lưu SHA-256)
    R-->>T: refresh token gốc
    T-->>S: cặp token
    S-->>Ctl: AuthResponse
    Ctl-->>C: 201 accessToken, refreshToken, tokenType, expiresIn
```

## 3. Activity diagram

Màu xanh là phần cấu thành chính đã có code, màu vàng là chưa có.

```mermaid
flowchart TD
    A(["Client gửi POST /api/v1/auth/register"]):::todo
    B["Spring Security: permitAll, stateless"]:::done
    C{"Body hợp lệ? @Valid"}:::todo
    E400(["400 VALIDATION_ERROR"]):::todo
    D{"Email đã dùng? (chính xác)"}:::todo
    E409a(["409 EMAIL_ALREADY_EXISTS"]):::todo
    F{"Username đã dùng? (không phân biệt hoa thường)"}:::todo
    E409b(["409 USERNAME_ALREADY_EXISTS"]):::todo
    G["Băm mật khẩu bằng BCrypt (PasswordEncoder)"]:::done
    H["Lưu UserEntity vào bảng users"]:::todo
    I{"DB từ chối vì trùng? (hai request cùng lúc)"}:::todo
    J["Tạo access token bằng JwtUtils"]:::done
    K["Sinh refresh token ngẫu nhiên, lưu SHA-256 vào refresh_tokens"]:::todo
    L(["201 Created: accessToken + refreshToken"]):::todo

    A --> B --> C
    C -- không --> E400
    C -- có --> D
    D -- có --> E409a
    D -- không --> F
    F -- có --> E409b
    F -- không --> G --> H --> I
    I -- có --> E409a
    I -- không --> J --> K --> L

    classDef done fill:#d1fae5,stroke:#059669,color:#064e3b;
    classDef todo fill:#fef3c7,stroke:#d97706,color:#78350f;
```

## 4. Thứ tự làm tiếp đề xuất

1. Đổi tên migration (#1), chạy app để Flyway tạo bảng.
2. `RefreshTokenEntity`, hai repository (#2, #3).
3. DTO và validation (#4), mô hình lỗi (#5, #6).
4. `RefreshTokenService`, `TokenIssuer`, `RegisterService` (#7, #8, #9).
5. `AuthController` (#10), chạy thử (#12), rồi viết test (#11).

Khi xong một mục, đổi `[ ]` thành `[x]`, và đổi `:::todo` thành `:::done` ở các nút tương ứng.

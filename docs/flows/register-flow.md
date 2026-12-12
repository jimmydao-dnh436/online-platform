# Endpoint `POST /api/v1/auth/register`: tiến độ và sơ đồ luồng

Cập nhật lần cuối: 2026-12-12. File ghi chú cá nhân để theo dõi (viết bằng tiếng Việt, tên lớp giữ nguyên tiếng Anh).
Hợp đồng API chính thức nằm ở [docs/api/API_REFERENCE.md](../api/API_REFERENCE.md) (mục `POST /api/v1/auth/register`).

Mermaid hiển thị trên GitHub, hoặc trong VS Code với extension hỗ trợ Mermaid.

## 1. Tiến độ

Quy ước: `[x]` đã có, `[ ]` chưa có. Tất cả mục của register đã có trong source hiện tại.
Register trả `201` với `ProfileResponse` (id, username, email, displayName, platformRole, status, createdAt), **không** trả token:
client phải gọi `POST /api/v1/auth/login` để lấy cặp token.

### Nền tảng

- [x] Dependency Flyway, PostgreSQL, Validation, Security trong `pom.xml`
- [x] `application.yaml`: datasource và `app.jwt.*` (đọc từ biến môi trường)
- [x] SQL bảng `users`, `refresh_tokens` (`V1__create_user_tables.sql`; tên file đã đúng chuẩn Flyway)
- [x] `JwtProperties`, `JwtConfig`, `JwtUtils`, `ClockConfig` (`pkg/jwtutils`)
- [x] `SecurityConfig` (`pkg/security`): `POST /api/v1/auth/register` là public, stateless, tắt CSRF, có CORS; `RateLimitFilter` và `AccountStateFilter` nằm trong chuỗi filter
- [x] `PasswordConfig` (BCrypt), đặt ở `pkg/config`
- [x] `UserEntity` (id UUIDv7, `@SQLRestriction` xóa mềm), `PlatformRole`, `AccountStatus`

### Các việc của register

| # | Việc | Vị trí | Trạng thái |
|---|---|---|---|
| 1 | Migration đúng tên Flyway | `db/migration` | [x] |
| 2 | `RefreshTokenEntity` | `user/model` | [x] |
| 3 | `UserRepository`, `RefreshTokenRepository` | `user/repository` | [x] |
| 4 | `AuthValidation`, `RegisterRequest`, `ProfileResponse` | `user/dto` | [x] |
| 5 | `ApiException`, `GlobalExceptionHandler` | `pkg/exception` | [x] |
| 6 | `AuthErrors` | `user/service` | [x] |
| 7 | `RegisterService` (trả `ProfileResponse`, không phát token) | `user/service` | [x] |
| 8 | `AuthController` (`POST /register`) | `user/controller` | [x] |
| 9 | Test: `JwtUtilsTest`, `RegisterServiceTest`, `RegisterRequestValidationTest`, `AuthControllerTest`, `AuthFlowIntegrationTest` | `src/test` | [x] |
| 10 | `RateLimitFilter` áp cho register (5 lần/phút theo IP + username/email, 60 lần/phút theo IP) | `pkg/security` | [x] |

`RefreshTokenService` và `TokenIssuer` vẫn tồn tại nhưng chỉ dùng cho login và refresh, không dùng cho register.

### Lưu ý về migration

Flyway chỉ nhận `V<số>__<mô tả>.sql` và không dùng file `.down.sql`. Hiện có V1 đến V22 trong `src/main/resources/db/migration`.
Không sửa migration đã áp dụng.

## 2. Sequence diagram

Tất cả thành phần dưới đây đã có code.

```mermaid
sequenceDiagram
    participant C as Client
    participant RL as RateLimitFilter
    participant SEC as SecurityFilterChain
    participant Ctl as AuthController
    participant S as RegisterService
    participant DB as PostgreSQL
    participant PE as PasswordEncoder

    C->>RL: POST /api/v1/auth/register
    alt vượt giới hạn
        RL-->>C: 429 RATE_LIMIT_EXCEEDED
    end
    RL->>SEC: chuyển request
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
    S->>DB: saveAndFlush users (role USER, status ACTIVE)
    alt hai request cùng lúc, DB từ chối vì trùng
        DB-->>S: lỗi vi phạm ràng buộc duy nhất
        S-->>C: 409 EMAIL_ALREADY_EXISTS hoặc USERNAME_ALREADY_EXISTS
    end
    S-->>Ctl: ProfileResponse
    Ctl-->>C: 201 id, username, email, displayName, platformRole, status, createdAt (không có token)
```

## 3. Activity diagram

```mermaid
flowchart TD
    A(["Client gửi POST /api/v1/auth/register"])
    R0{"RateLimitFilter còn lượt?"}
    E429(["429 RATE_LIMIT_EXCEEDED"])
    B["Spring Security: permitAll, stateless"]
    C{"Body hợp lệ? @Valid"}
    E400(["400 VALIDATION_ERROR"])
    D{"Email đã dùng? (chính xác)"}
    E409a(["409 EMAIL_ALREADY_EXISTS"])
    F{"Username đã dùng? (không phân biệt hoa thường)"}
    E409b(["409 USERNAME_ALREADY_EXISTS"])
    G["Băm mật khẩu bằng BCrypt (PasswordEncoder)"]
    H["Lưu UserEntity vào bảng users (saveAndFlush)"]
    I{"DB từ chối vì trùng? (hai request cùng lúc)"}
    L(["201 Created: ProfileResponse, không có token"])

    A --> R0
    R0 -- không --> E429
    R0 -- có --> B --> C
    C -- không --> E400
    C -- có --> D
    D -- có --> E409a
    D -- không --> F
    F -- có --> E409b
    F -- không --> G --> H --> I
    I -- có --> E409a
    I -- không --> L
```

## 4. Việc đã hoàn thành

Luồng register đã được cài đặt đầy đủ. Bước tiếp theo của người dùng là `POST /api/v1/auth/login` (xem [auth-flow.md](auth-flow.md)).

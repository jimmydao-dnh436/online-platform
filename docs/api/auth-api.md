# Auth API — Account & Access Control Module

Module: `auth` · Base path: `/api/v1/auth` · Version: 0.1 (basic JWT flow, no Redis)

## 1. Overview

The module authenticates users and issues tokens. All other modules rely on the access token
to identify the caller.

### Authorization model

Authorization is split into two layers:

| Layer              | Owned by        | What it answers                                  | Where it is stored            |
|--------------------|-----------------|--------------------------------------------------|-------------------------------|
| **Platform role**  | `auth` (this doc) | "Is this account a platform administrator?"    | `users.platform_role`, and the `roles` claim of the access token |
| **Course role**    | `course` module | "What may this user do **in this course**?" (owner, instructor, teaching assistant, student) | `course_members` table, checked on every request |

An account is just an identity. Anyone can create a course (and becomes its owner) and anyone can
enrol in other courses, so there is no "student account" or "instructor account".
Course roles are deliberately **not** part of the access token: they differ per course and can change
while a token is still valid.

| Platform role | Description                                                          |
|---------------|----------------------------------------------------------------------|
| `USER`        | Default for every self-registered account.                           |
| `ADMIN`       | Platform administrator (manages users, courses, reports). Created from seed data only, never through the API. |

| Account status | Meaning                                                                         |
|----------------|---------------------------------------------------------------------------------|
| `ACTIVE`       | Can log in and refresh tokens.                                                  |
| `LOCKED`       | Blocked by an administrator, data is kept. Login and refresh are denied.        |

A deleted account (soft delete, `deleted_at` set) is treated as non-existent: it cannot log in or refresh,
and its username and email become available again.

## 2. Token model

| Token         | Format                     | Lifetime | Stored on server               | Sent as                                   |
|---------------|----------------------------|----------|--------------------------------|-------------------------------------------|
| Access token  | JWT, signed HS256          | 15 min   | No (stateless)                 | Header `Authorization: Bearer <token>`    |
| Refresh token | Opaque random string (256-bit) | 7 days | Yes — SHA-256 hash in PostgreSQL | JSON body of `/refresh` and `/logout` |

Access token claims:

```json
{
  "iss": "online-platform",
  "sub": "3f6c2a1e-8b1d-4c1e-9a55-2f0d7c9b1e42",
  "jti": "b7d0e0f4-2a51-4b8f-9f3e-6a1c0d8e7f11",
  "iat": 1790700000,
  "exp": 1790700900,
  "email": "learner@example.com",
  "roles": ["USER"]
}
```

- `sub` is the user id (UUID). Other modules read it to know "who is calling".
- `roles` holds the **platform role** only (`["USER"]` or `["ADMIN"]`), mapped to the Spring authority
  `ROLE_<name>` (e.g. `ROLE_ADMIN`). Course roles are looked up by the `course` module per request.
- `jti` is unused in v0.1; reserved for the Redis blacklist in a later version.

Refresh token rules:

- **Rotation:** every successful `/refresh` revokes the old refresh token and returns a new pair.
- **Reuse detection:** if an already-revoked refresh token is presented, all refresh tokens of that
  user are revoked (the user must log in again on every device).
- Tokens are never stored in plain text; only their SHA-256 hash is persisted.

## 3. Conventions

- Content type: `application/json; charset=utf-8`.
- Timestamps: ISO-8601 UTC, e.g. `2026-09-30T08:15:00Z`.
- Password strength is checked only when a password is **set** (register, reset, change), never at login,
  so a later change of the rules does not lock existing users out. The same rule applies to
  `newPassword` in the planned password endpoints.
- Emails are **case-sensitive**: they are stored and compared exactly as typed, so `A@x.com` and
  `a@x.com` are different accounts. Usernames, by contrast, are matched ignoring case (see below).
- Usernames are unique **ignoring case** (`Nam` and `nam` are the same account) but are stored and
  displayed exactly as typed. Allowed characters: letters, digits, `_`, `.` and `-`; 3–30 characters.
  The `@` character is not allowed, so a login identifier containing `@` is always an email.
- Errors use RFC 9457 Problem Details plus a machine-readable `code`:

```json
{
  "type": "about:blank",
  "title": "Unauthorized",
  "status": 401,
  "detail": "Username/email or password is incorrect",
  "instance": "/api/v1/auth/login",
  "code": "INVALID_CREDENTIALS"
}
```

Validation errors add an `errors` map (field → message):

```json
{
  "title": "Bad Request",
  "status": 400,
  "detail": "Validation failed",
  "code": "VALIDATION_ERROR",
  "errors": { "email": "must be a well-formed email address" }
}
```

### Error codes

| HTTP | `code`                  | When                                                        |
|------|-------------------------|-------------------------------------------------------------|
| 400  | `VALIDATION_ERROR`      | Request body fails validation.                              |
| 401  | `INVALID_CREDENTIALS`   | Unknown username/email or wrong password (deliberately not distinguished). |
| 401  | `INVALID_REFRESH_TOKEN` | Refresh token unknown, expired, or revoked.                 |
| 401  | *(empty body)*          | Missing/invalid/expired access token. See `WWW-Authenticate` header. |
| 403  | `ACCOUNT_LOCKED`        | Account status is `LOCKED`.                                 |
| 403  | *(empty body)*          | Authenticated but role not allowed for the endpoint.        |
| 404  | `USER_NOT_FOUND`        | Token is valid but the user no longer exists.               |
| 409  | `EMAIL_ALREADY_EXISTS`  | Registering with an email already in use.                   |
| 409  | `USERNAME_ALREADY_EXISTS` | Registering with a username already in use (case-insensitive). |

## 4. Endpoint summary

| # | Method | Path                         | Auth         | Status  | Description                         |
|---|--------|------------------------------|--------------|---------|-------------------------------------|
| 1 | POST   | `/api/v1/auth/register`      | Public       | v0.1    | Create account and log in           |
| 2 | POST   | `/api/v1/auth/login`         | Public       | v0.1    | Log in with username or email, and password |
| 3 | POST   | `/api/v1/auth/refresh`       | Public       | v0.1    | Exchange refresh token for new pair |
| 4 | POST   | `/api/v1/auth/logout`        | Public       | v0.1    | Revoke a refresh token              |
| 5 | GET    | `/api/v1/auth/me`            | Bearer token | v0.1    | Current user's profile              |
| 6 | POST   | `/api/v1/auth/forgot-password` | Public     | Planned | Send password-reset email           |
| 7 | POST   | `/api/v1/auth/reset-password`  | Public     | Planned | Set new password with reset token   |
| 8 | PUT    | `/api/v1/auth/me/password`   | Bearer token | Planned | Change password while logged in     |

> Locking/unlocking accounts belongs to the Administration module
> (e.g. `PATCH /api/v1/admin/users/{id}/status`) and is out of scope for this document.

## 5. Endpoint details

### 5.1 `POST /api/v1/auth/register`

Creates a new account and returns a token pair, so the client is logged in immediately.

Request:

```json
{
  "username": "NguyenVanA",
  "email": "learner@example.com",
  "password": "S3curePass!",
  "displayName": "Nguyen Van A"
}
```

| Field         | Type   | Required | Rules                                                     |
|---------------|--------|----------|-----------------------------------------------------------|
| `username`    | string | yes      | 3–30 chars of `A-Z a-z 0-9 _ . -`; unique ignoring case   |
| `email`       | string | yes      | Valid email, max 255 chars; unique and case-sensitive (stored exactly as typed) |
| `password`    | string | yes      | 8–72 chars with at least one uppercase letter (`A-Z`), one digit and one special character (ASCII punctuation). 72 is the BCrypt limit (it ignores later bytes). |
| `displayName` | string | yes      | 1–100 chars; any characters, may repeat across users      |

The new account always gets platform role `USER` and status `ACTIVE`. The client cannot choose a role.

Response `201 Created`:

```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "refreshToken": "q3Vx0mN8...",
  "tokenType": "Bearer",
  "expiresIn": 900
}
```

`expiresIn` is the access-token lifetime in seconds.

Errors: `400 VALIDATION_ERROR`, `409 EMAIL_ALREADY_EXISTS`, `409 USERNAME_ALREADY_EXISTS`.

### 5.2 `POST /api/v1/auth/login`

Request:

```json
{
  "identifier": "NguyenVanA",
  "password": "S3curePass!"
}
```

| Field        | Type   | Required | Rules                                                              |
|--------------|--------|----------|--------------------------------------------------------------------|
| `identifier` | string | yes      | A username (case-insensitive) or an email (case-sensitive, matched exactly). Contains `@` → email. |
| `password`   | string | yes      | Not empty                                                          |

Response `200 OK`: same body as 5.1.

Errors: `400 VALIDATION_ERROR`, `401 INVALID_CREDENTIALS`, `403 ACCOUNT_LOCKED`.

### 5.3 `POST /api/v1/auth/refresh`

Call when the access token has expired (API returned 401) or shortly before `expiresIn` elapses.

Request:

```json
{ "refreshToken": "q3Vx0mN8..." }
```

| Field          | Type   | Required | Rules                                   |
|----------------|--------|----------|-----------------------------------------|
| `refreshToken` | string | yes      | Not blank. The raw token returned by register, login or a previous refresh. |

Response `200 OK`: a **new** pair (same body as 5.1). The old refresh token can no longer be used.
The new access token is built exactly like the one issued at login.

Rules, checked in this order:

1. The token is looked up by its SHA-256 hash. Unknown, expired, or belonging to a deleted account:
   `401 INVALID_REFRESH_TOKEN`.
2. The token was already revoked: this is **reuse**. All refresh tokens of that user are revoked and the
   response is `401 INVALID_REFRESH_TOKEN` (the user must log in again on every device).
3. The account is `LOCKED`: `403 ACCOUNT_LOCKED`. The token is not consumed.
4. The presented token is revoked and a new pair is issued. If another request revoked the same token first
   (two simultaneous refreshes), the loser is treated as reuse (rule 2).

Errors: `400 VALIDATION_ERROR`, `401 INVALID_REFRESH_TOKEN`, `403 ACCOUNT_LOCKED`.

### 5.4 `POST /api/v1/auth/logout`

Revokes the given refresh token. The endpoint is public so that a client whose access token has
already expired can still log out. It is idempotent: unknown or already-revoked tokens also return 204.

Request:

```json
{ "refreshToken": "q3Vx0mN8..." }
```

Response `204 No Content`, whether the token was active, already revoked, expired or unknown.
Logging out does **not** count as reuse and never revokes other sessions.

Errors: `400 VALIDATION_ERROR` (body missing, or `refreshToken` blank).

> Limitation (v0.1): the access token stays valid until it expires (max 15 min).
> The client must delete it locally. The Redis version will blacklist its `jti`.

### 5.5 `GET /api/v1/auth/me`

Headers: `Authorization: Bearer <accessToken>`

Response `200 OK`:

```json
{
  "id": "3f6c2a1e-8b1d-4c1e-9a55-2f0d7c9b1e42",
  "username": "NguyenVanA",
  "email": "learner@example.com",
  "displayName": "Nguyen Van A",
  "platformRole": "USER",
  "status": "ACTIVE",
  "createdAt": "2026-09-30T08:15:00Z"
}
```

The user is identified by the `sub` claim of the access token and read from the database on every call,
so the response always shows the current display name, role and status. A `LOCKED` account whose access
token has not expired yet still gets `200` here, with `"status": "LOCKED"`; it cannot refresh or log in.

Errors: `401` (missing/invalid/expired token, empty body), `404 USER_NOT_FOUND` (valid token, but the
account was deleted after the token was issued).

### 5.6 `POST /api/v1/auth/forgot-password` *(planned)*

Request: `{ "email": "learner@example.com" }` (matched exactly, like at login)

Response `202 Accepted` — always, even if the email does not exist (prevents account enumeration).
A single-use reset token (valid 30 min) is emailed to the user.

### 5.7 `POST /api/v1/auth/reset-password` *(planned)*

Request: `{ "resetToken": "...", "newPassword": "N3wPass!" }`

Response `204 No Content`. All refresh tokens of the user are revoked.

Errors: `400 VALIDATION_ERROR`, `400 INVALID_RESET_TOKEN`.

### 5.8 `PUT /api/v1/auth/me/password` *(planned)*

Headers: `Authorization: Bearer <accessToken>`

Request: `{ "currentPassword": "S3curePass!", "newPassword": "N3wPass!" }`

Response `204 No Content`. All other sessions (refresh tokens) are revoked.

Errors: `400 VALIDATION_ERROR`, `401 INVALID_CREDENTIALS`.

## 6. Client integration notes (React / PWA)

1. After login/register, keep `accessToken` in memory and `refreshToken` in persistent storage
   (e.g. IndexedDB) so the PWA can resume after reload or offline periods.
2. Attach `Authorization: Bearer <accessToken>` to every protected request.
3. On `401` from a protected API: call `/refresh` once, retry the original request; if refresh also
   fails, redirect to login.
4. Queue concurrent requests during a refresh so only **one** `/refresh` call is made
   (otherwise rotation + reuse detection will log the user out).
5. Offline: requests queued while offline may carry an expired access token — refresh first when
   connectivity returns, then replay the queue.

## 7. Configuration

| Property                     | Env var       | Default          | Notes                                  |
|------------------------------|---------------|------------------|----------------------------------------|
| `app.jwt.secret`             | `JWT_SECRET`  | — (required)     | Base64, ≥ 32 bytes. Never commit it.   |
| `app.jwt.issuer`             | —             | `online-platform`|                                        |
| `app.jwt.access-token-ttl`   | —             | `15m`            |                                        |
| `app.jwt.refresh-token-ttl`  | —             | `7d`             |                                        |

### Trying the API in Swagger UI

Swagger UI is served by springdoc at `http://localhost:8080/swagger-ui.html`; the OpenAPI document is at
`/v3/api-docs`. Both are public so they can be opened before logging in.

1. `POST /api/v1/auth/register` (or `/login`), then copy `accessToken` and `refreshToken` from the response.
2. Press **Authorize**, paste the `accessToken` (without the word `Bearer`) and confirm.
3. `GET /api/v1/auth/me` now returns the profile. Without the token it returns 401.
4. `POST /api/v1/auth/refresh` with the `refreshToken` returns a new pair. Send the same old token again and
   it returns 401, and the new refresh token is revoked too (reuse detection).
5. `POST /api/v1/auth/logout` with a refresh token returns 204; refreshing with it afterwards returns 401.

Only `/me` carries the lock icon, so Swagger UI sends the `Authorization` header only there. This matters:
a bad or expired token on a public endpoint is rejected with 401 before the endpoint runs.

To switch the documentation off on production set `springdoc.api-docs.enabled=false` and
`springdoc.swagger-ui.enabled=false`.

## 8. Roadmap

| Version | Change                                                                                  |
|---------|-----------------------------------------------------------------------------------------|
| 0.1     | Register, login, refresh (rotation), logout, me. Refresh tokens in PostgreSQL.          |
| 0.2     | Forgot/reset/change password.                                                           |
| 0.3     | Redis: move refresh tokens to Redis with TTL, blacklist access-token `jti` on logout, login rate limiting. |

## 9. Flow diagrams

> Informative. The diagrams use the internal class names of the auth module so the implementation can be
> followed; the contract itself is sections 3 to 5. Render them with any Mermaid-capable viewer
> (GitHub, or VS Code with a Mermaid extension).

### 9.1 Register (`POST /api/v1/auth/register`)

```mermaid
sequenceDiagram
    participant C as Client (React)
    participant Ctl as AuthController
    participant S as RegisterService
    participant DB as PostgreSQL
    participant PE as PasswordEncoder (BCrypt)
    participant T as TokenIssuer
    participant J as JwtUtils
    participant E as JwtEncoder (Nimbus)
    participant R as RefreshTokenService

    C->>Ctl: POST /register {username, email, password, displayName}
    Ctl->>Ctl: @Valid (rules in section 5.1)
    alt validation fails
        Ctl-->>C: 400 VALIDATION_ERROR
    end
    Ctl->>S: register(request)
    Note over S,DB: One transaction: all rows are saved or none
    S->>DB: email already used? (exact match)
    alt email taken
        S-->>C: 409 EMAIL_ALREADY_EXISTS
    end
    S->>DB: username already used? (ignore case)
    alt username taken
        S-->>C: 409 USERNAME_ALREADY_EXISTS
    end
    S->>PE: encode(password)
    PE-->>S: BCrypt hash
    S->>DB: INSERT users (platform_role USER, status ACTIVE)
    S->>T: issueFor(user)
    T->>J: generateAccessToken(userId, email, platformRole)
    J->>E: encode(header, claims)
    Note over E: Signs with HMAC-SHA256 using the SecretKey built once at startup by JwtConfig
    E-->>J: header.payload.signature
    J-->>T: access token
    T->>R: issue(user)
    R->>DB: INSERT refresh_tokens (SHA-256 hash only)
    R-->>T: raw refresh token
    T-->>S: token pair
    S-->>C: 201 {accessToken, refreshToken, tokenType, expiresIn}
```

Activity diagram:

```mermaid
flowchart TD
    Start([POST /register]) --> V{"Body valid? Rules of section 5.1"}
    V -- no --> E400([400 VALIDATION_ERROR])
    V -- yes --> EM{"Email already used? Exact match"}
    EM -- yes --> E409E([409 EMAIL_ALREADY_EXISTS])
    EM -- no --> UN{"Username already used? Ignoring case"}
    UN -- yes --> E409U([409 USERNAME_ALREADY_EXISTS])
    UN -- no --> H["Hash the password with BCrypt"]
    H --> INS["INSERT the user: role USER, status ACTIVE"]
    INS --> RACE{"Unique index violated? Another request won the race"}
    RACE -- "email index" --> E409E
    RACE -- "username index" --> E409U
    RACE -- no --> TOK["Issue an access token and a refresh token (only its hash is stored)"]
    TOK --> OK([201 token pair])
```

Notes:

- The database never receives the raw password or the raw refresh token, only their hashes.
- The access token is signed by the `JwtEncoder` bean (Spring Security's `NimbusJwtEncoder`, backed by the
  Nimbus JOSE+JWT library). Its key is created once at application startup, not per request.
- The client cannot choose its platform role; the new account is always `USER`.

### 9.2 Login (`POST /api/v1/auth/login`)

```mermaid
sequenceDiagram
    participant C as Client (React)
    participant Ctl as AuthController
    participant S as LoginService
    participant DB as PostgreSQL
    participant PE as PasswordEncoder (BCrypt)
    participant T as TokenIssuer
    participant J as JwtUtils
    participant E as JwtEncoder (Nimbus)
    participant R as RefreshTokenService

    C->>Ctl: POST /login {identifier, password}
    Ctl->>Ctl: @Valid
    alt validation fails
        Ctl-->>C: 400 VALIDATION_ERROR
    end
    Ctl->>S: login(request)
    alt identifier contains @
        S->>DB: find by email (exact, case-sensitive)
    else otherwise
        S->>DB: find by username (ignore case)
    end
    DB-->>S: user with password hash, or nothing
    alt no user found
        S-->>C: 401 INVALID_CREDENTIALS
    end
    S->>PE: matches(typed password, stored hash)
    PE-->>S: true or false
    alt password mismatch
        S-->>C: 401 INVALID_CREDENTIALS
    end
    alt account status is LOCKED
        S-->>C: 403 ACCOUNT_LOCKED
    end
    S->>T: issueFor(user)
    T->>J: generateAccessToken(userId, email, platformRole)
    J->>E: encode(header, claims)
    E-->>J: header.payload.signature
    J-->>T: access token
    T->>R: issue(user)
    R->>DB: INSERT refresh_tokens (SHA-256 hash only)
    R-->>T: raw refresh token
    T-->>S: token pair
    S-->>C: 200 {accessToken, refreshToken, tokenType, expiresIn}
```

Activity diagram:

```mermaid
flowchart TD
    Start([POST /login]) --> V{"Body valid? identifier and password not blank"}
    V -- no --> E400([400 VALIDATION_ERROR])
    V -- yes --> LEN{"Password at most 72 bytes? BCrypt limit"}
    LEN -- no --> E401([401 INVALID_CREDENTIALS])
    LEN -- yes --> FIND{"Identifier contains @ ?"}
    FIND -- yes --> BYE["Load the account by email, exact match"]
    FIND -- no --> BYU["Load the account by username, ignoring case"]
    BYE --> CHK
    BYU --> CHK["AuthenticationManager compares the password with the BCrypt hash. An unknown account still costs one comparison"]
    CHK --> OKP{"Account found and password matches?"}
    OKP -- no --> E401
    OKP -- yes --> LK{"Status LOCKED?"}
    LK -- yes --> E403([403 ACCOUNT_LOCKED])
    LK -- no --> TOK["Issue an access token and a new refresh token"]
    TOK --> OK([200 token pair])
```

Notes:

- An unknown user and a wrong password return the **same** `401 INVALID_CREDENTIALS`, so the response does not
  reveal which identifiers are registered.
- The status is checked **after** the password, so only someone who knows the correct password learns that an
  account is locked.
- Every login creates a new refresh token, so each device or session has its own and can be revoked alone.

### 9.3 Refresh (`POST /api/v1/auth/refresh`)

Class names are the proposed ones for the new code: `RefreshService` is the use case, `RefreshTokenService`
(already present) gains the lookup and revoke methods.

```mermaid
sequenceDiagram
    participant C as Client (React)
    participant Ctl as AuthController
    participant S as RefreshService
    participant R as RefreshTokenService
    participant DB as PostgreSQL
    participant T as TokenIssuer
    participant J as JwtUtils

    C->>Ctl: POST /refresh {refreshToken}
    Ctl->>Ctl: @Valid (refreshToken not blank)
    alt validation fails
        Ctl-->>C: 400 VALIDATION_ERROR
    end
    Ctl->>S: refresh(request)
    S->>R: findByRawToken(refreshToken)
    R->>R: hash = SHA-256(raw token)
    R->>DB: SELECT refresh_tokens WHERE token_hash = hash
    DB-->>R: row or nothing
    alt no row
        S-->>C: 401 INVALID_REFRESH_TOKEN
    end
    alt row already revoked (reuse)
        S->>R: revokeAllOfUser(row.userId)
        R->>DB: UPDATE refresh_tokens SET revoked_at = now WHERE user_id = row.userId AND revoked_at IS NULL
        Note over R,DB: RefreshService.refresh is marked noRollbackFor ApiException, so this UPDATE is committed although the 401 below is thrown. Without it the exception would roll the UPDATE back.
        S-->>C: 401 INVALID_REFRESH_TOKEN
    end
    alt row expired
        S-->>C: 401 INVALID_REFRESH_TOKEN
    end
    S->>DB: SELECT users WHERE id = row.userId (live accounts only)
    alt account missing (deleted)
        S-->>C: 401 INVALID_REFRESH_TOKEN
    end
    alt account status is LOCKED
        S-->>C: 403 ACCOUNT_LOCKED
    end
    S->>R: revoke(row.id)
    R->>DB: UPDATE refresh_tokens SET revoked_at = now WHERE id = row.id AND revoked_at IS NULL
    DB-->>R: number of rows updated
    alt 0 rows (another request revoked it first)
        S->>R: revokeAllOfUser(row.userId)
        S-->>C: 401 INVALID_REFRESH_TOKEN
    end
    S->>T: issueFor(user)
    T->>J: generateAccessToken(userId, email, platformRole)
    J-->>T: access token
    T->>R: issue(user)
    R->>DB: INSERT refresh_tokens (SHA-256 hash only)
    R-->>T: raw refresh token
    T-->>S: token pair
    S-->>C: 200 {accessToken, refreshToken, tokenType, expiresIn}
```

Activity diagram:

```mermaid
flowchart TD
    Start([POST /refresh]) --> V{"refreshToken present and not blank?"}
    V -- no --> E400([400 VALIDATION_ERROR])
    V -- yes --> L["Hash with SHA-256 and look the row up by hash"]
    L --> F{"Row found?"}
    F -- no --> E401([401 INVALID_REFRESH_TOKEN])
    F -- yes --> RV{"Already revoked?"}
    RV -- yes --> RA["Revoke all refresh tokens of the user, committed"]
    RA --> E401
    RV -- no --> EX{"Expired?"}
    EX -- yes --> E401
    EX -- no --> U{"Live account exists?"}
    U -- no --> E401
    U -- yes --> LK{"Status LOCKED?"}
    LK -- yes --> E403([403 ACCOUNT_LOCKED])
    LK -- no --> RT["Revoke the presented token (conditional UPDATE)"]
    RT --> ONE{"Exactly one row updated?"}
    ONE -- no --> RA
    ONE -- yes --> NEW["Issue a new access token and a new refresh token"]
    NEW --> OK([200 new token pair])
```

Notes:

- Rotation: the presented token is revoked in the same transaction that stores the new one, so a client
  never holds two usable refresh tokens from one refresh.
- The revoking `UPDATE` is conditional on `revoked_at IS NULL` and the row count is checked. Reading the row and
  then writing it back would let two simultaneous requests both succeed with the same token.
- A locked account is rejected **before** the token is consumed, so unlocking the account makes the old
  token usable again (until it expires).

### 9.4 Logout (`POST /api/v1/auth/logout`)

```mermaid
sequenceDiagram
    participant C as Client (React)
    participant Ctl as AuthController
    participant S as LogoutService
    participant R as RefreshTokenService
    participant DB as PostgreSQL

    C->>Ctl: POST /logout {refreshToken}
    Ctl->>Ctl: @Valid (refreshToken not blank)
    alt validation fails
        Ctl-->>C: 400 VALIDATION_ERROR
    end
    Ctl->>S: logout(request)
    S->>R: revokeByRawToken(refreshToken)
    R->>R: hash = SHA-256(raw token)
    R->>DB: UPDATE refresh_tokens SET revoked_at = now WHERE token_hash = hash AND revoked_at IS NULL
    DB-->>R: 0 or 1 rows updated
    Note over R: The row count is ignored: unknown, expired and already revoked tokens are not errors
    R-->>S: done
    S-->>C: 204 No Content
```

Activity diagram:

```mermaid
flowchart TD
    Start([POST /logout]) --> V{"refreshToken present and not blank?"}
    V -- no --> E400([400 VALIDATION_ERROR])
    V -- yes --> H["Hash with SHA-256"]
    H --> U["Revoke the row with that hash if it is still active"]
    U --> OK([204 No Content])
```

Notes:

- The endpoint is public and needs no access token, so a client whose access token has expired can still log out.
- It never reveals whether the token existed, and it never touches the user's other sessions.
- The access token stays valid until it expires (see the limitation in 5.4).

### 9.5 Current user (`GET /api/v1/auth/me`)

Unlike the other auth endpoints, this one is protected. The token is checked by Spring Security **before** the
controller runs, so a missing or bad token never reaches `GlobalExceptionHandler`.

```mermaid
sequenceDiagram
    participant C as Client (React)
    participant F as BearerTokenAuthenticationFilter
    participant D as JwtDecoder (Nimbus)
    participant Ctl as AuthController
    participant S as ProfileService
    participant DB as PostgreSQL

    C->>F: GET /me with header Authorization Bearer accessToken
    F->>D: decode(accessToken)
    Note over D: Checks the HS256 signature, expiry and issuer
    alt missing, malformed, bad signature or expired
        F-->>C: 401 empty body, WWW-Authenticate header
    end
    D-->>F: Jwt (sub = user id)
    F->>Ctl: request continues, Jwt available as @AuthenticationPrincipal
    Ctl->>S: getProfile(UUID.fromString(sub))
    S->>DB: SELECT users WHERE id = sub (live accounts only)
    DB-->>S: user or nothing
    alt no row (account deleted)
        S-->>C: 404 USER_NOT_FOUND
    end
    S-->>Ctl: profile data
    Ctl-->>C: 200 {id, username, email, displayName, platformRole, status, createdAt}
```

Activity diagram:

```mermaid
flowchart TD
    Start([GET /me]) --> T{"Valid bearer token? Signature, expiry, issuer"}
    T -- no --> E401([401 empty body])
    T -- yes --> ID["Read the user id from the sub claim"]
    ID --> Q["Load the live account from the database"]
    Q --> X{"Account found?"}
    X -- no --> E404([404 USER_NOT_FOUND])
    X -- yes --> OK([200 profile])
```

Notes:

- The profile is read from the database, not copied from the token, so it is always current.
- A `LOCKED` account with a still-valid access token gets `200` with `status: LOCKED` until the token expires.
- Password hash and refresh tokens are never part of the response.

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

Response `200 OK`: a **new** pair (same body as 5.1). The old refresh token can no longer be used.

Errors: `400 VALIDATION_ERROR`, `401 INVALID_REFRESH_TOKEN`, `403 ACCOUNT_LOCKED`.

### 5.4 `POST /api/v1/auth/logout`

Revokes the given refresh token. The endpoint is public so that a client whose access token has
already expired can still log out. It is idempotent: unknown or already-revoked tokens also return 204.

Request:

```json
{ "refreshToken": "q3Vx0mN8..." }
```

Response `204 No Content`.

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

Errors: `401` (missing/invalid token), `404 USER_NOT_FOUND`.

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

Notes:

- An unknown user and a wrong password return the **same** `401 INVALID_CREDENTIALS`, so the response does not
  reveal which identifiers are registered.
- The status is checked **after** the password, so only someone who knows the correct password learns that an
  account is locked.
- Every login creates a new refresh token, so each device or session has its own and can be revoked alone.

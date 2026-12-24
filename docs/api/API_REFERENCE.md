# LearnAnywhere API Reference

Base URL: `/api/v1`. Format: JSON (`application/json`), UUID identifiers, ISO-8601 UTC timestamps.
This document is derived from the backend source (Spring Boot, Spring Security, Spring Modulith, PostgreSQL, Flyway V1 to V25).
Every endpoint section lists access rule, request, response, errors, the logic in execution order, and the backend technique involved.

## Endpoint index


**Module: user (auth) - `AuthController`, `@RequestMapping("/api/v1/auth")`, 8 endpoints**

- `POST /api/v1/auth/register`
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/refresh`
- `POST /api/v1/auth/logout`
- `GET /api/v1/auth/me`
- `PUT /api/v1/auth/me/password`
- `POST /api/v1/auth/forgot-password`
- `POST /api/v1/auth/reset-password`

**Module: accessibility - `PreferenceController`, `@RequestMapping("/api/v1/me/preferences")`, 3 endpoints**

- `GET /api/v1/me/preferences`
- `PUT /api/v1/me/preferences`
- `POST /api/v1/me/preferences/reset`

**Module: admin - 5 controllers, 9 endpoints**

- `GET /api/v1/admin/users`
- `PATCH /api/v1/admin/users/{userId}/status`
- `GET /api/v1/admin/courses`
- `PATCH /api/v1/admin/courses/{courseId}/visibility`
- `GET /api/v1/admin/reports`
- `GET /api/v1/admin/reports/{reportId}`
- `POST /api/v1/admin/reports/{reportId}/resolution`
- `GET /api/v1/admin/dashboard`
- `GET /api/v1/admin/audit-log`

**Module: course**

- `GET /api/v1/categories`
- `POST /api/v1/categories/add`
- `PATCH /api/v1/categories/{categoryId}/visibility`
- `GET /api/v1/admin/categories`
- `GET /api/v1/courses`
- `GET /api/v1/courses/{slug}`
- `GET /api/v1/instructor/courses`
- `POST /api/v1/instructor/courses`
- `GET /api/v1/instructor/courses/{courseId}`
- `PATCH /api/v1/instructor/courses/{courseId}`
- `PATCH /api/v1/instructor/courses/{courseId}/visibility`
- `GET /api/v1/instructor/courses/{courseId}/team`
- `POST /api/v1/instructor/courses/{courseId}/team`
- `PATCH /api/v1/instructor/courses/{courseId}/team/{userId}`
- `DELETE /api/v1/instructor/courses/{courseId}/team/{userId}`
- `GET /api/v1/instructor/assisted-courses`
- `GET /api/v1/instructor/courses/{courseId}/sections`
- `POST /api/v1/instructor/courses/{courseId}/sections`
- `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}`
- `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}`
- `PUT /api/v1/instructor/courses/{courseId}/sections/order`
- `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons`
- `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}`
- `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}`
- `PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order`

**Module: learning**

- `POST /api/v1/learning/courses/{courseId}/enrolment`
- `DELETE /api/v1/learning/courses/{courseId}/enrolment`
- `GET /api/v1/learning/courses/{courseId}/enrolment`
- `GET /api/v1/learning/my-courses`
- `GET /api/v1/learning/courses/{courseId}/outline`
- `GET /api/v1/learning/courses/{courseId}/lessons/{lessonId}`
- `PUT /api/v1/learning/courses/{courseId}/lessons/{lessonId}/position`
- `POST /api/v1/learning/courses/{courseId}/lessons/{lessonId}/complete`
- `GET /api/v1/learning/courses/{courseId}/resume`
- `GET /api/v1/learning/courses/{courseId}/progress`
- `GET /api/v1/learning/courses/{courseId}/learners`
- `POST /api/v1/learning/sync`

**Module: offline**

- `GET /api/v1/offline/practice-packages/{assessmentId}`
- `POST /api/v1/offline/sync`

**Module: assessment**

- `GET /api/v1/courses/{courseId}/assessments`
- `POST /api/v1/courses/{courseId}/assessments`
- `POST /api/v1/assessments/{assessmentId}/questions`
- `POST /api/v1/assessments/{assessmentId}/publish`
- `GET /api/v1/assessments/{assessmentId}/authoring`
- `PATCH /api/v1/assessments/{assessmentId}`
- `PATCH /api/v1/assessments/{assessmentId}/questions/{questionId}`
- `DELETE /api/v1/assessments/{assessmentId}/questions/{questionId}`

**Execution and grading**

- `POST /api/v1/assessments/{assessmentId}/attempts`
- `GET /api/v1/attempts/{attemptId}`
- `PUT /api/v1/attempts/{attemptId}/answers`
- `GET /api/v1/assessments/{assessmentId}/attempts`
- `GET /api/v1/attempts/{attemptId}/grading`
- `POST /api/v1/attempts/{attemptId}/submit`
- `PUT /api/v1/attempts/{attemptId}/grade`
- `GET /api/v1/attempts/{attemptId}/result`
- `GET /api/v1/me/attempts`

**Module: interaction**

- `GET /api/v1/lessons/{lessonId}/discussion`
- `POST /api/v1/lessons/{lessonId}/discussion`
- `PATCH /api/v1/comments/{commentId}`
- `DELETE /api/v1/comments/{commentId}`
- `POST /api/v1/comments/{commentId}/reports`

**Announcements**

- `POST /api/v1/instructor/courses/{courseId}/announcements`
- `GET /api/v1/courses/{courseId}/announcements`

**Deadline reminders**

- `POST /api/v1/instructor/courses/{courseId}/deadline-reminders`
- `GET /api/v1/instructor/courses/{courseId}/deadline-reminders`
- `PATCH /api/v1/instructor/courses/{courseId}/deadline-reminders/{reminderId}`
- `DELETE /api/v1/instructor/courses/{courseId}/deadline-reminders/{reminderId}`

**Notifications**

- `GET /api/v1/notifications`
- `GET /api/v1/notifications/unread-count`
- `PATCH /api/v1/notifications/{notificationId}/read`
- `POST /api/v1/notifications/read-all`

**Notification preferences**

- `GET /api/v1/notification-preferences`
- `PATCH /api/v1/notification-preferences`

## 0. Cross-cutting behaviour

### 0.1 Authentication

| Item | Behaviour |
|---|---|
| Scheme | Stateless bearer token: `Authorization: Bearer <accessToken>`. No cookie, no server session, CSRF disabled for that reason (`SecurityConfig`). |
| Access token | Signed JWT, lifetime `app.jwt.access-token-ttl` = 15 minutes, issuer `online-platform`. Claims: `sub` (user id), `email`, `roles` (platform roles `USER` / `ADMIN`), `ver` (account session version). |
| Refresh token | Opaque, lifetime `app.jwt.refresh-token-ttl` = 7 days, rotated on every refresh, reuse of an already rotated token is detected (see the auth section). Returned in the response body, not in a cookie. |
| Public routes | `POST /auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `/auth/forgot-password`, `/auth/reset-password`; `GET /courses`, `GET /courses/{slug}`, `GET /categories`. Swagger and `/v3/api-docs` are public but disabled unless `SPRINGDOC_ENABLED=true`. |
| Everything else | `anyRequest().authenticated()`; `/api/v1/admin/**` additionally requires platform role `ADMIN` (`hasRole("ADMIN")`). |
| Invalid token | A bad, forged or expired bearer token gets `401` even on a public route, because `BearerTokenAuthenticationFilter` runs before the authorization rules. A client with a stale token must refresh instead of being treated as a guest. The 401 body of that filter is empty (Spring Security entry point). |

Filter order inside the security chain: `RateLimitFilter` (before token verification, so attempts are counted even with a bad token) → `BearerTokenAuthenticationFilter` (verifies signature, expiry, issuer) → `AccountStateFilter` → authorization rules → `@PreAuthorize` → controller → service checks.

### 0.2 Account state check on every request

`AccountStateFilter` reads the account row (`AccountSessionLookup`) on every authenticated request. It rejects a token whose signature is valid but whose account no longer allows it:

| HTTP | `code` | When |
|---|---|---|
| 401 | `TOKEN_REVOKED` | Account missing or soft-deleted, `ver` claim absent or different from `users.auth_version`. `auth_version` is increased on password change, password reset and account lock, which invalidates all earlier access tokens at once. |
| 401 | `ACCOUNT_LOCKED` | Account status is locked. |

The public POST auth routes skip this filter so a client holding a revoked token can still log in, refresh or log out. If the lookup fails (database down), the request is not let through.

### 0.3 Rate limiting

`RateLimitFilter` limits `POST /auth/login`, `/auth/register`, `/auth/forgot-password`, `/auth/reset-password`. Every call consumes an attempt, successful or not. Two token buckets must both have room (`KeyedRateLimiter`, in memory of one instance, idle buckets evicted after 2 minutes):

| Bucket | Key | Capacity per minute |
|---|---|---|
| Per identity | endpoint + client IP + the normalised field that endpoint itself uses: `identifier` (login) or `email` (register, forgot-password) | 5 |
| Per IP | endpoint + client IP | 60 |

When the body gives no usable identity (reset-password, malformed or oversized body) the identity is empty, which falls back to the stricter 5 per IP rule. The client address is `request.getRemoteAddr()`; `X-Forwarded-For` is not trusted. Routes are matched with the same path matcher as the authorization rules (on the decoded path), so a percent-encoded spelling of a limited path is counted too. The IP bucket is checked first so a refused scan does not allocate identity buckets. Refusal: `429 RATE_LIMIT_EXCEEDED`, written directly by the filter. `PUT /auth/me/password` has its own per-user limit of 5 per minute inside the service, same code. The limiter is per instance; a multi-instance deployment needs a shared store.

### 0.4 Authorization model (RBAC)

Authorization is permission based. Roles map to permissions in three tables (`roles`, `permissions`, `role_permissions`, seeded by Flyway V8, V16, V21, V25; V23 removes `assessment:grades:publish`) and are loaded into an immutable registry (`RolePermissionRegistry`) at startup. Startup fails if the `Permission` enum and the table differ, so a permission cannot be used without being seeded.

| Scope | Role | Who has it | Source |
|---|---|---|---|
| Platform | `ACCOUNT` | every active account | implicit |
| Platform | `ADMIN` | token role `ADMIN` | `users.platform_role` via JWT |
| Course | `COURSE_ADMIN` | creator of the course | `courses.instructor_id` |
| Course | `INSTRUCTOR` (teaching assistant) | member added by the course admin | `course_team_members` |
| Course | `STUDENT` | active or completed enrolment | `enrolments` |

| Permission | Granted to |
|---|---|
| `course:create`, `enrolment:self` | ACCOUNT |
| `category:manage`, `course:moderate` | ADMIN |
| `course:update`, `course:content:update`, `course:visibility`, `course:team:manage`, `assessment:create`, `assessment:update`, `assessment:publish`, `assessment:grade` | COURSE_ADMIN |
| `course:content:read`, `course:learners:read`, `discussion:moderate` | COURSE_ADMIN, INSTRUCTOR |
| `learning:study`, `assessment:take` | STUDENT |

Extra rule: an INSTRUCTOR whose `course_team_members.can_grade` flag is on also holds `assessment:grade` (`AccessPolicy`, `CourseRoles.canGrade`). Course-scoped permissions are evaluated in the service of the module that owns the resource (the course id is looked up from the resource), because the path often contains only the resource id. Platform permissions are checked at the endpoint with `@PreAuthorize("hasAuthority('...')")`. Ownership rules ("this attempt belongs to the caller") are separate business rules, not RBAC. `ApiPermissionMatrixMvcTest` fails if any endpoint has no declared permission row.

A denied request answers `403` with `code` `ACCESS_DENIED` (endpoint level, `ProblemAccessDeniedHandler`) or a module specific code at service level (for example `COURSE_FORBIDDEN`, `DISCUSSION_FORBIDDEN`, `COMMENT_FORBIDDEN`).

### 0.5 Error format

All errors use RFC 9457 Problem Details (`application/problem+json`) plus a machine-readable `code`:

```json
{ "type": "about:blank", "title": "Conflict", "status": 409, "detail": "Human readable message",
  "instance": "/api/v1/...", "code": "SOME_CODE" }
```

Validation errors add `errors`, a map of field to message. Clients must branch on `code`, never on `detail`.

| HTTP | `code` | Source |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `@Valid` failed (with `errors`), a constraint on a single controller parameter failed (`HandlerMethodValidationException`, also with `errors`), body missing or not valid JSON, path/query value cannot be converted |
| 400 | `MISSING_PARAMETER` | required query parameter absent |
| 404 | `NOT_FOUND` | no route for the path |
| 405 | `METHOD_NOT_ALLOWED` | route exists, method does not |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | content type other than JSON |
| 409 | `CONCURRENT_UPDATE` | optimistic lock failure or database constraint violation (`OptimisticLockingFailureException`, `DataIntegrityViolationException`); the client reloads and retries |
| 401 | `TOKEN_REVOKED`, `ACCOUNT_LOCKED` | section 0.2 |
| 429 | `RATE_LIMIT_EXCEEDED` | section 0.3 |

Handlers, both in `shared.error`: `ApiExceptionHandler` (every controller, including the account endpoints, whose error bodies therefore carry `type` like all others) and `FrameworkExceptionHandler` (lowest precedence: 404, 405, 415, missing parameter, and `400 VALIDATION_ERROR` with an `errors` map when a constraint on a single controller parameter fails). Module business errors are thrown as `ApiException(status, code, message)` and carry their own codes, listed per endpoint.

### 0.6 Pagination

Page number is 0-based. Default size 20, maximum 50 (`shared.web.Pages`); a smaller than 1 size becomes the default, a larger one is capped, a negative page becomes 0, and a very large page number is limited so that the row offset fits an `int` (the result is simply an empty page). Paged responses have the shape `{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }` unless an endpoint states otherwise.

### 0.7 URL fields

`contentUrl` and `thumbnailUrl` accept only absolute `http` or `https` URLs (`shared.web.HttpUrls`); other schemes such as `javascript:` are rejected with a validation error. Migration V18 cleared such values that already existed. The backend stores URL strings only; there is no file storage service.

### 0.8 Cross-module rules

Modules call each other only through public APIs (`UserApi`, `CourseApi`, `LearningApi`, `AssessmentApi`, ...) and Spring Modulith events; identifiers cross boundaries, never JPA associations. `ModularityTests` enforces the dependency graph. Events are stored in `event_publication` (V7) and republished at startup when incomplete (`republish-outstanding-events-on-restart`), so listeners get at-least-once delivery.

## Module: user (auth) - `AuthController`, `@RequestMapping("/api/v1/auth")`, 8 endpoints

Password rule: 8–72 ASCII characters (BCrypt byte limit), containing at least one uppercase letter, one digit, and one special character (ASCII punctuation).

### `POST /api/v1/auth/register`
**Purpose:** Create a USER/ACTIVE account without logging the user in.
**Access:** public (`SecurityConfig.PUBLIC_POST_ENDPOINTS`); rate limited.
**Request**
- Headers: `Content-Type: application/json`. No path/query params.
- Body (`RegisterRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| username | string | yes | `@NotBlank`, regex `[A-Za-z0-9_.-]{3,30}` |
| email | string | yes | `@NotBlank @Email`, max 255; stored exactly as typed (case-sensitive) |
| password | string | yes | `@NotBlank`, password rule above |
| displayName | string | yes | `@NotBlank`, max 100 |

```json
{ "username": "demo.user", "email": "demo@example.com", "password": "Example#2024", "displayName": "Demo User" }
```
**Success response:** `201 Created`, `ProfileResponse`:

| field | type | note |
|---|---|---|
| id | UUID | |
| username, email, displayName | string | as stored |
| platformRole | `USER` \| `ADMIN` | always `USER` here |
| status | `ACTIVE` \| `LOCKED` | always `ACTIVE` here |
| createdAt | ISO-8601 | |

```json
{ "id": "00000000-0000-7000-8000-000000000001", "username": "demo.user", "email": "demo@example.com", "displayName": "Demo User", "platformRole": "USER", "status": "ACTIVE", "createdAt": "2026-01-01T00:00:00Z" }
```
No token is returned; the client must call `/login`.
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | bean validation / bad JSON |
| 409 | EMAIL_ALREADY_EXISTS | `existsByEmail` (exact match) true, or unique index `uq_users_email` violated in a race |
| 409 | USERNAME_ALREADY_EXISTS | case-insensitive match (`lower(username)`), or `uq_users_username` race |
| 429 | RATE_LIMIT_EXCEEDED | rate limit |

**Logic:**
1. `RateLimitFilter` (identity = email) -> `@Valid` binding by `AuthController`.
2. `RegisterService.register` (`@Transactional`): `existsByEmail` -> 409; `existsByUsernameCaseInsensitive` -> 409 (cheap checks before hashing).
3. Build `UserEntity`; BCrypt-hash password (`PasswordEncoder`); role/status keep defaults USER/ACTIVE (client cannot choose).
4. `saveAndFlush` so a unique-index violation surfaces inside the method; `DataIntegrityViolationException` with constraint name containing `uq_users_email` / `uq_users_username` is translated to the 409 codes; any other violation propagates (ends as 409 `CONCURRENT_UPDATE` via `ApiExceptionHandler`).
5. Return `ProfileResponse` (no hash, no token). No event or audit entry.
**Backend techniques:** BCrypt hashing (`PasswordConfig`); DB unique partial indexes (`WHERE deleted_at IS NULL`, V1) as the real uniqueness guarantee with check-then-insert as fast path; `lower(username)` index matched by an explicit `lower(...)` JPQL; ASCII-only password cap so 72 chars = 72 BCrypt bytes; in-memory rate limiting.

### `POST /api/v1/auth/login`
**Purpose:** Verify username-or-email plus password and issue an access/refresh token pair.
**Access:** public; rate limited.
**Request**
- Body (`LoginRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| identifier | string | yes | `@NotBlank`, max 255; contains `@` -> email (exact, case-sensitive) else username (case-insensitive) |
| password | string | yes | `@NotBlank`; no strength rule at login; > 72 UTF-8 bytes is rejected as invalid credentials |

```json
{ "identifier": "demo.user", "password": "Example#2024" }
```
**Success response:** `200 OK`, `AuthResponse`:

| field | type | note |
|---|---|---|
| accessToken | string | JWT |
| refreshToken | string | opaque, 43 chars |
| tokenType | string | `Bearer` |
| expiresIn | number | access TTL in seconds (900 with defaults) |

```json
{ "accessToken": "<jwt>", "refreshToken": "<opaque-43-chars>", "tokenType": "Bearer", "expiresIn": 900 }
```
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | missing/blank field, identifier > 255 |
| 401 | INVALID_CREDENTIALS | password > 72 bytes; unknown identifier; wrong password (indistinguishable); the password was changed or reset, or the account deleted, while the request was being checked |
| 403 | ACCOUNT_LOCKED | password correct but status LOCKED |
| 429 | RATE_LIMIT_EXCEEDED | rate limit |

**Logic:**
1. `RateLimitFilter` (identity = identifier) -> bean validation.
2. `LoginService.login` (`@Transactional`): `fitsBcryptLimit` else 401.
3. `AuthenticationManager.authenticate` -> `AuthUserDetailsService.loadUserByUsername` (`findByEmail` if identifier has `@`, else `findByUsernameCaseInsensitive`; soft-deleted rows invisible via `@SQLRestriction`) -> `DaoAuthenticationProvider` BCrypt compare. `BadCredentialsException` -> 401 `INVALID_CREDENTIALS`.
4. Only after the password matched: `user.locked()` -> 403 `ACCOUNT_LOCKED` (so lock state is not leaked to guessers). `AuthUserDetails` keeps Spring's account flags true on purpose.
5. The account row is locked (`FOR NO KEY UPDATE`) and read again: a lock, deletion or password change committed meanwhile is refused. 6. `TokenIssuer.issueFor`: JWT with `roles=[role]`, `ver=users.auth_version`; `RefreshTokenService.issue` inserts a new `refresh_tokens` row (one per login/device) in the same transaction. Failures are logged as `security_event=LOGIN_FAILED` with the user id only (no identifier, password or token).
**Backend techniques:** Spring Security `AuthenticationManager`/`UserDetailsService`; BCrypt; JWT HS256 via `JwtEncoder` with `ver` claim tied to `users.auth_version`; refresh token hashed with SHA-256 (random 256-bit, so a fast hash suffices); same error for unknown user and wrong password; rate limit per IP+identifier.

### `POST /api/v1/auth/refresh`
**Purpose:** Exchange a refresh token for a new token pair (rotation) with reuse detection.
**Access:** public (`PUBLIC_POST_ENDPOINTS`); not in the rate-limited path set.
**Request**
- Body (`RefreshTokenRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| refreshToken | string | yes | `@NotBlank`, `@Size(max=512)` |

```json
{ "refreshToken": "<opaque-43-chars>" }
```
**Success response:** `200 OK`, `AuthResponse` (same table as login) with a new access token and a new refresh token.
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | blank / > 512 chars / bad JSON |
| 401 | INVALID_REFRESH_TOKEN | hash not found; token already revoked (for any reason); token expired; account deleted |
| 403 | ACCOUNT_LOCKED | account LOCKED (token not consumed) |

**Logic:**
1. `RefreshService.refresh` is `@Transactional(noRollbackFor = ApiException.class)`.
2. `RefreshTokenService.findOwner` (SHA-256 of the raw value, unique index `uq_refresh_tokens_hash`) -> else 401; then the account row is locked (`FOR NO KEY UPDATE`) before the token is read, so a concurrent refresh, logout, password change or lock is ordered against this call.
3. `revokedAt != null` -> 401. If `revoked_reason` (V24) is `ROTATED`, or NULL (revoked before the reason was recorded), this is reuse: every session of the user is revoked with reason `REUSE_DETECTED` (`noRollbackFor` keeps that revocation committed although the 401 is thrown) and `security_event=REFRESH_TOKEN_REUSE` is logged. A token revoked by logout, password change or reset, or account lock is only refused; other sessions stay.
4. `expiresAt` not after now -> 401 (nothing written).
5. Live account (soft-deleted invisible) -> else 401. Status LOCKED -> 403 (nothing written).
6. `revokeIfActive(tokenId, ROTATED)`: conditional UPDATE `... WHERE id=:id AND revoked_at IS NULL`, a second guard behind the account lock; 0 rows -> treated as reuse: revoke all, 401.
7. `TokenIssuer.issueFor` with the account's current role and `auth_version`; new refresh row inserted.
**Backend techniques:** refresh-token rotation + reuse detection of rotated tokens (kill-switch for all sessions of the user), account row lock; `noRollbackFor` so a side effect survives an exception; atomic conditional UPDATE instead of read-then-write for race safety; hash-only storage.

### `POST /api/v1/auth/logout`
**Purpose:** Revoke one refresh token (end one device session).
**Access:** public (so an expired access token can still log out); not rate limited.
**Request**
- Body: `RefreshTokenRequest` (as in refresh).

```json
{ "refreshToken": "<opaque-43-chars>" }
```
**Success response:** `204 No Content`, empty body, always (unknown, expired or already revoked tokens included).
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | blank / > 512 chars / bad JSON |

**Logic:**
1. Bean validation.
2. `LogoutService.logout` (`@Transactional`): find the token's owner and lock that account row (so a refresh of the same token cannot mistake the logout for reuse), then `UPDATE refresh_tokens SET revoked_at=now, revoked_reason='LOGOUT' WHERE token_hash=:h AND revoked_at IS NULL`. Unknown tokens are ignored (idempotent; no existence leak). Other sessions untouched.
3. The access token is stateless and is NOT revoked: it stays valid until `exp` (<= 15 min) unless `auth_version` is bumped by another action.
**Backend techniques:** idempotent revoke by hash; no token blacklist (`jti` is generated but unused).

### `GET /api/v1/auth/me`
**Purpose:** Return the profile of the caller, read fresh from the database.
**Access:** authenticated (`anyRequest().authenticated()`); identity = `sub` claim of the verified JWT (`@AuthenticationPrincipal Jwt`), never a URL id; `AccountStateFilter` also runs.
**Request**
- Header: `Authorization: Bearer <accessToken>`. No params/body.
**Success response:** `200 OK`, `ProfileResponse` (table as in register).
```json
{ "id": "00000000-0000-7000-8000-000000000001", "username": "demo.user", "email": "demo@example.com", "displayName": "Demo User", "platformRole": "USER", "status": "ACTIVE", "createdAt": "2026-01-01T00:00:00Z" }
```
**Errors:**

| HTTP | code | when |
|---|---|---|
| 401 | (empty body) | no/invalid/expired token |
| 401 | TOKEN_REVOKED | account gone or `ver` != `auth_version` (e.g. after password change/reset/lock) |
| 401 | ACCOUNT_LOCKED | account LOCKED (rejected by `AccountStateFilter` before the controller) |
| 404 | USER_NOT_FOUND | account soft-deleted between filter and service (practically a race) |

**Logic:**
1. `BearerTokenAuthenticationFilter` verifies signature, expiry, issuer. 2. `AccountStateFilter`: `AccountSessionLookup.find(sub)` per request (DB read) -> `TOKEN_REVOKED` / `ACCOUNT_LOCKED`. 3. `ProfileService.getProfile` (`@Transactional(readOnly=true)`): `findById` -> `ProfileResponse.from` or 404. Because of step 2 a LOCKED account never reaches step 3.
**Backend techniques:** stateless JWT + per-request session-version check (`ver` claim vs `users.auth_version`) for immediate revocation; `@SQLRestriction("deleted_at IS NULL")` soft delete.

### `PUT /api/v1/auth/me/password`
**Purpose:** Change the password of the logged-in user and invalidate other sessions.
**Access:** authenticated (JWT `sub`); not in `RateLimitFilter`, but `ChangePasswordService` limits 5 attempts/min per user id (in-memory `KeyedRateLimiter<UUID>`).
**Request**
- Header: `Authorization: Bearer <accessToken>`.
- Body (`ChangePasswordRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| currentPassword | string | yes | `@NotBlank`; > 72 bytes treated as wrong |
| newPassword | string | yes | `@NotBlank`, password rule |

```json
{ "currentPassword": "Example#2024", "newPassword": "Another#2025" }
```
**Success response:** `204 No Content`, empty body.
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | bean validation |
| 400 | SAME_PASSWORD | `newPassword` equals `currentPassword` |
| 401 | INVALID_CREDENTIALS | current password wrong (or > 72 bytes) |
| 401 | TOKEN_REVOKED / ACCOUNT_LOCKED / (empty) | see common errors |
| 403 | ACCOUNT_LOCKED | the account was locked after the bearer token was accepted |
| 404 | USER_NOT_FOUND | account missing |
| 429 | RATE_LIMIT_EXCEEDED | > 5 calls/min for this user (thrown by the service, counted for right and wrong attempts, before any hashing) |

**Logic (`@Transactional`):**
1. Bean validation. 2. `attempts.tryAcquire(userId)` else 429. 3. Lock the account row and read it, else 404; LOCKED -> 403. 4. `fitsBcryptLimit` and `passwordEncoder.matches(current, hash)` else 401 `INVALID_CREDENTIALS`. 5. `currentPassword.equals(newPassword)` -> 400 `SAME_PASSWORD`. 6. Set BCrypt hash of new password, `save`. 7. `revokeAllOfUser` (all refresh tokens, reason `PASSWORD_CHANGED`). 8. `PasswordResetTokenRepository.invalidateActiveOfUser` (outstanding reset links die). 9. `users.bumpAuthVersion` (`auth_version = auth_version + 1`, flushAutomatically) must return 1 else 404. `security_event=PASSWORD_CHANGED` is logged. All in one transaction; any failure rolls all back.
**Backend techniques:** atomic SQL increment of `auth_version` (not read-modify-write; `auth_version` column is `updatable=false` on the entity) so every access token issued before, including the caller's current one, is rejected at once with 401 `TOKEN_REVOKED`; per-user rate limiting; BCrypt. Consequence: the client must log in again after success.

### `POST /api/v1/auth/forgot-password`
**Purpose:** Create a single-use password-reset token and email it, without revealing whether the account exists.
**Access:** public; rate limited (identity = `email`).
**Request**
- Body (`ForgotPasswordRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| email | string | yes | `@NotBlank @Email`, max 255 |

```json
{ "email": "demo@example.com" }
```
**Success response:** `202 Accepted`, empty body, for every well-formed request (unknown email, LOCKED account, mail failure included).
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | bean validation |
| 429 | RATE_LIMIT_EXCEEDED | rate limit (the only non-202 outcome besides 400) |

**Logic:**
1. Rate limit -> validation.
2. `PasswordResetService.requestReset` (`@Transactional`): trim email; `findByEmail` (exact, case-sensitive), then the account row is locked and its status read again. Not found or status LOCKED -> return silently (202).
3. `invalidateActiveOfUser` (marks earlier unused tokens used).
4. 32 random bytes (`SecureRandom`) -> URL-safe Base64 raw token; store SHA-256 hash in `password_reset_tokens` (V2) with `expires_at = now + 30 min`.
5. Register a `TransactionSynchronization.afterCommit` callback that calls `PasswordResetEmailSender.sendWithRetry` (3 attempts); failures are logged and swallowed. The sender is currently a stub (`deliver` only logs at debug, never the token). Unverified: no real SMTP adapter exists in the code read, so no email is actually sent.
**Backend techniques:** enumeration-safe constant 202; after-commit hook via `TransactionSynchronizationManager` instead of `@TransactionalEventListener` because Spring Modulith would persist the event payload (raw token) in `event_publication`; hash-only token storage; per-identity rate limiting.

### `POST /api/v1/auth/reset-password`
**Purpose:** Set a new password using a reset token and revoke all sessions.
**Access:** public; rate limited (identity "" -> 5/min per IP).
**Request**
- Body (`ResetPasswordRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| resetToken | string | yes | `@NotBlank`, max 512 |
| newPassword | string | yes | `@NotBlank`, password rule |

```json
{ "resetToken": "<reset-token>", "newPassword": "Another#2025" }
```
**Success response:** `204 No Content`, empty body.
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | bean validation; or password > 72 bytes (service guard) |
| 400 | INVALID_RESET_TOKEN | hash unknown, already used, expired, user deleted, or lost the single-use race. Locking an account and changing or resetting a password invalidate the outstanding tokens, so an old link of a locked account gets this code |
| 403 | ACCOUNT_LOCKED | token still unused but account LOCKED (token not consumed); locking through the API invalidates tokens first, so this is only a defence in depth |
| 429 | RATE_LIMIT_EXCEEDED | rate limit |

**Logic (`@Transactional`):**
1. `fitsBcryptLimit` first (a rejected password does not burn the token). 2. Find token by SHA-256 hash; check `usedAt == null` and `expiresAt > now`. 3. Lock the account row and read it (else `INVALID_RESET_TOKEN`); LOCKED -> 403. 4. `markAsUsedIfActive` = `UPDATE ... SET used_at=:now WHERE id=:id AND used_at IS NULL`; != 1 -> `INVALID_RESET_TOKEN` (concurrent use). 5. Set new BCrypt hash, `save`. 6. Invalidate the other reset tokens and `revokeAllOfUser` (reason `PASSWORD_RESET`). 7. `bumpAuthVersion` must return 1, else `INVALID_RESET_TOKEN`; outstanding access tokens are rejected at once. `security_event=PASSWORD_RESET` is logged. Commit is atomic.
**Backend techniques:** single-use token via conditional UPDATE; session invalidation by `auth_version` bump; BCrypt; hash-only token storage. Reset does not log the user in.

## Module: accessibility - `PreferenceController`, `@RequestMapping("/api/v1/me/preferences")`, 3 endpoints
Common: access = authenticated (`anyRequest().authenticated()` in `SecurityConfig`; no `@PreAuthorize`). The owner is the JWT `sub`; there is no id in the URL, so only the caller's own row is reachable. Table `user_preferences` (V5): PK/FK `user_id -> users(id) ON DELETE CASCADE`, `font_scale` CHECK 80..150, `theme` CHECK `LIGHT|DARK`, `high_contrast`, `revision`, `updated_at`. Errors use `shared.error.ApiExceptionHandler`.

`PreferenceResponse` (success body of all three): 

| field | type | note |
|---|---|---|
| fontScale | int | 80..150, percent (default 100) |
| theme | `LIGHT` \| `DARK` | default `LIGHT` |
| highContrast | boolean | default false |
| revision | int | 0 = nothing stored yet (defaults returned); first write = 1; +1 per write |
| updatedAt | ISO-8601 or null | null when nothing stored |

### `GET /api/v1/me/preferences`
**Purpose:** Read the caller's display preferences, or defaults if none were saved.
**Access:** authenticated (SecurityConfig); own data only (JWT `sub`).
**Request:** header `Authorization: Bearer <accessToken>`; no params/body.
**Success response:** `200 OK`, `PreferenceResponse`.
```json
{ "fontScale": 100, "theme": "LIGHT", "highContrast": false, "revision": 0, "updatedAt": null }
```
**Errors:** only the common 401 variants.
**Logic:** 1. `PreferenceService.getPreferences` (`@Transactional(readOnly=true)`). 2. `findById(userId)` -> mapped; absent -> `PreferenceResponse.defaults()` (nothing is written).

### `PUT /api/v1/me/preferences`
**Purpose:** Replace the caller's preferences (upsert), optionally guarded by an expected revision.
**Access:** authenticated (SecurityConfig); own row only.
**Request**
- Header `Authorization: Bearer <accessToken>`. Body (`UpdatePreferenceRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| fontScale | integer | yes | `@NotNull`, `@Min(80)`, `@Max(150)` |
| theme | enum | yes | `@NotNull`, `LIGHT` or `DARK` (other value -> unreadable body -> 400) |
| highContrast | boolean | yes | `@NotNull` |
| expectedRevision | integer | no | `@Min(0)`; the `revision` last read (0 = none stored). Absent = last write wins |

```json
{ "fontScale": 120, "theme": "DARK", "highContrast": true, "expectedRevision": 1 }
```
**Success response:** `200 OK`, `PreferenceResponse` read back after the write.
```json
{ "fontScale": 120, "theme": "DARK", "highContrast": true, "revision": 2, "updatedAt": "2026-01-01T00:00:00Z" }
```
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | field missing/out of range (with `errors` map); bad enum or JSON (no map) |
| 409 | PREFERENCES_REVISION_CONFLICT | `expectedRevision` given and differs from stored revision; body has extra property `currentRevision` (0 if no row) |

**Logic (`@Transactional`):**
1. Bean validation. 2. `expectedRevision == null`: `repository.upsert` = native `INSERT ... ON CONFLICT (user_id) DO UPDATE` setting the three fields, `revision = revision + 1`, `updated_at = CURRENT_TIMESTAMP`. 3. Otherwise `upsertIfRevision`: one statement that inserts only if `expectedRevision = 0` or a row with that revision exists, and on conflict updates only `WHERE revision = :expectedRevision`; returns affected rows. 4. 0 rows -> read current revision (`findById`, else 0) and throw 409 with `currentRevision`. 5. Read the row back (`findById`) and return it. Both queries use `flushAutomatically`/`clearAutomatically` so the read sees the write.
**Backend techniques:** atomic upsert (`ON CONFLICT`) with no read-modify-write race; optimistic concurrency via an explicit `revision` compared inside the SQL statement (two devices cannot both win; PostgreSQL re-evaluates the WHERE after a concurrent writer commits); optional token keeps older clients working; extra Problem Details property.

### `POST /api/v1/me/preferences/reset`
**Purpose:** Reset the caller's preferences to defaults (100 / LIGHT / false).
**Access:** authenticated (SecurityConfig); own row only.
**Request:** header `Authorization: Bearer <accessToken>`; no body/params.
**Success response:** `200 OK`, `PreferenceResponse`. Example after reset of an existing row at revision 2:
```json
{ "fontScale": 100, "theme": "LIGHT", "highContrast": false, "revision": 3, "updatedAt": "2026-01-01T00:00:00Z" }
```
**Errors:** only the common 401 variants.
**Logic (`@Transactional`):** 1. `repository.upsert` with the defaults (insert with revision 1, or update and `revision + 1`; it is a write even when values are already default). 2. `findById` and return. No revision check is offered here.
**Backend techniques:** same atomic upsert as PUT.

## Module: admin - 5 controllers, 9 endpoints
Common to all admin endpoints:
- Access: `SecurityConfig` rule `requestMatchers("/api/v1/admin/**").hasRole("ADMIN")` (JWT `roles` claim contains `ADMIN` -> authority `ROLE_ADMIN`); non-admin gets 403 `ACCESS_DENIED` before the controller. Each controller (except course visibility) also calls `CurrentUserProvider.requireAdmin(request)` (re-check of `request.isUserInRole("ADMIN")`, 403 `ADMIN_ONLY`, 401 `UNAUTHENTICATED` if no principal). With real JWT auth this second check is redundant, so `ADMIN_ONLY`/`UNAUTHENTICATED` are normally unreachable.
- Pagination (`shared.web.Pages.of`): query `page` (Integer, 0-based, default 0, negative -> 0) and `size` (default 20, `<1` -> 20, capped at 50). Response is Spring Data `PagedModel`: `{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }`. A non-numeric `page`/`size` -> 400 `VALIDATION_ERROR`.
- Cross-module calls go through `shared.contract.AccountAdministration` / `ContentModeration` (looked up with `ObjectProvider.getIfAvailable()`; absent bean -> 503 `FEATURE_NOT_READY`) and `course.CourseApi`, `learning.LearningApi`.
- Audit entries: table `audit_entries` (V4, widened by V19) + `audit_entry_details`; written by `AuditLogService.record` inside the same transaction as the change.

### `GET /api/v1/admin/users`
**Purpose:** List and search user accounts, newest first.
**Access:** role ADMIN (SecurityConfig `hasRole("ADMIN")`; `requireAdmin`).
**Request**
- Query: `q` (string, optional; trimmed, blank = no filter; case-insensitive "contains" on username, email or displayName; `%`, `_`, `!` match literally), `status` (`ACTIVE`|`LOCKED`, optional; other value -> 400), `page`, `size` (see above). Header `Authorization: Bearer <accessToken>`.
**Success response:** `200 OK`, `PagedModel<UserAccountView>`:

| field | type | note |
|---|---|---|
| id | UUID | |
| username, email, displayName | string | |
| platformRole | string | `USER` or `ADMIN` |
| status | string | `ACTIVE` or `LOCKED` |
| createdAt | ISO-8601 | |

```json
{ "content": [ { "id": "00000000-0000-7000-8000-000000000001", "username": "demo.user", "email": "demo@example.com", "displayName": "Demo User", "platformRole": "USER", "status": "ACTIVE", "createdAt": "2026-01-01T00:00:00Z" } ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 } }
```
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | bad `status` enum, non-numeric `page`/`size` |
| 401/403 | see common / `ACCESS_DENIED` | not authenticated / not ADMIN |
| 503 | FEATURE_NOT_READY | no `AccountAdministration` bean |

**Logic:** 1. security rule + `requireAdmin`. 2. `UserAdministrationService.search` (`@Transactional(readOnly=true)`): blank `q` -> null, `status` -> name. 3. `AccountAdministrationService.searchUsers` -> `UserRepository.searchForAdministration`: JPQL `searchByPattern` with `lower(...) like lower(cast(:pattern as string)) escape '!'` over username/email/displayName, optional status, `order by createdAt desc, id desc`; soft-deleted rows excluded by `@SQLRestriction`. 4. Map entity to `UserAccountView` (no password hash).
**Backend techniques:** Spring Data `Page`/`PagedModel`; LIKE escaping; explicit `cast(... as string)` so a null parameter has a type in PostgreSQL; module boundary via a shared-kernel interface.

### `PATCH /api/v1/admin/users/{userId}/status`
**Purpose:** Lock or unlock an account (never an ADMIN account or the caller).
**Access:** role ADMIN (SecurityConfig; `requireAdmin`).
**Request**
- Path: `userId` (UUID). Body (`ChangeAccountStatusRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| status | `ACTIVE` \| `LOCKED` | yes | `@NotNull` |
| reason | string | no | `@Size(max=500)`; stored trimmed, blank -> null |

```json
{ "status": "LOCKED", "reason": "Repeated spam" }
```
**Success response:** `200 OK`, `UserAccountView` after the change (same table as the list; unchanged view when status already equals the request).
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | bad UUID/enum/body, reason > 500 |
| 404 | USER_NOT_FOUND | no live account with this id |
| 409 | CANNOT_LOCK_SELF | `userId` equals caller id (applies to lock and unlock) |
| 409 | CANNOT_LOCK_ADMIN | target has platform role ADMIN (lock and unlock) |
| 503 | FEATURE_NOT_READY | no `AccountAdministration` bean |

**Logic (`UserAdministrationService.changeStatus`, `@Transactional`):**
1. Validation. 2. `lockUser` (row lock, so a second administrator waits and then sees the new status) -> 404. 3. self check -> 409. 4. `hasAdminRole` -> 409. 5. If current status equals requested: return the account, no write, no audit, no event (idempotent). 6. `AccountAdministrationService.changeStatus` (joins the transaction): load entity, set status; if LOCKED: `revokeAllOfUser` refresh tokens (reason `ACCOUNT_LOCKED`), invalidate unused password-reset tokens and `bumpAuthVersion`, so the user's existing access token fails with 401 `TOKEN_REVOKED` on its next request; unlock only changes status (no bump, revoked refresh tokens stay revoked, user logs in again). 7. `auditLog.record` action `ACCOUNT_LOCKED`/`ACCOUNT_UNLOCKED`, target type `ACCOUNT`, details `before`/`after`. 8. `ApplicationEventPublisher.publishEvent(AdminEvents.AccountStatusChanged)` (consumed by `interaction.service.InteractionEventListener` with `@ApplicationModuleListener`, which creates a notification after commit).
**Backend techniques:** one transaction for status + token revocation + audit (NFR-REL-03); Spring Modulith event (persisted in `event_publication`, delivered after commit, at-least-once) for the notification; `auth_version` bump for immediate session invalidation; idempotent no-op path.

### `GET /api/v1/admin/courses`
**Purpose:** List and search courses of every status, most recently updated first.
**Access:** role ADMIN (SecurityConfig; `requireAdmin`).
**Request**
- Query: `q` (optional; trimmed; case-insensitive contains on course title OR description), `status` (optional string `DRAFT`|`PUBLISHED`|`HIDDEN`, case-insensitive, trimmed), `page`, `size`.
**Success response:** `200 OK`, `PagedModel<AdminCourseResponse>`:

| field | type | note |
|---|---|---|
| id | UUID | |
| title | string | |
| status | string | the course status (`DRAFT`/`PUBLISHED`/`HIDDEN`) taken from `CourseRef.visibility` |
| ownerId | UUID | course `instructorId` |
| ownerName | string | owner display name (batched lookup; may be null if missing) |
| thumbnailUrl | string | may be null |
| hiddenByAdmin | boolean | true when an administrator hid the course, so its owner cannot publish it again |

```json
{ "content": [ { "id": "00000000-0000-7000-8000-0000000000c1", "title": "Intro to Java", "status": "PUBLISHED", "ownerId": "00000000-0000-7000-8000-000000000002", "ownerName": "Demo Owner", "thumbnailUrl": null, "hiddenByAdmin": false } ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 } }
```
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | `status` not DRAFT/PUBLISHED/HIDDEN (`errors.status`), non-numeric paging |
| 503 | FEATURE_NOT_READY | only when the `UnavailableCourseApi` fallback is active (no real `CourseApi` bean) |

**Logic:** 1. security + `requireAdmin`. 2. `CourseModerationService.search` (`readOnly`): normalise status, validate against the set -> 400. 3. `CourseApi.searchCourses` (`CourseApiAdapter`): `CourseSpecification.byFilter` (status equals, keyword lower-like on title/description with LIKE escaping), sort forced to `updatedAt desc, id desc` (stable paging), then `toRefs` resolves owner names in one batch call. 4. `AdminCourseResponse.from`.
**Backend techniques:** JPA `Specification`; deterministic sort for stable pages; batched owner-name lookup (avoids N+1).

### `PATCH /api/v1/admin/courses/{courseId}/visibility`
**Purpose:** Hide a PUBLISHED course (or take over a hide made by its owner), or restore a course that an admin hid.
**Access:** role ADMIN (SecurityConfig) AND authority `course:moderate` (`@PreAuthorize("hasAuthority('course:moderate')")`; granted to platform role ADMIN by `role_permissions` in V8, mapped to authorities by `JwtPermissionAuthoritiesConverter`). No `requireAdmin` call in this method.
**Request**
- Path: `courseId` (UUID). Body (`ChangeCourseVisibilityRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| visibility | `HIDDEN` \| `PUBLISHED` | yes | `@NotNull` (`DRAFT` is not a valid value -> 400) |
| reason | string | no | `@Size(max=500)`; stored trimmed, blank -> null |

```json
{ "visibility": "HIDDEN", "reason": "Policy violation" }
```
**Success response:** `200 OK`, `AdminCourseResponse` after the change (table as in the course list; `status` is the new status). If the course already has the requested status: same 200 body, nothing written.
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | missing/invalid `visibility`, reason > 500, bad UUID |
| 403 | ACCESS_DENIED | not ADMIN or lacks `course:moderate` |
| 404 | COURSE_NOT_FOUND | no such course |
| 409 | INVALID_VISIBILITY_CHANGE | hide a DRAFT course; restore a course that is not HIDDEN |
| 409 | COURSE_NOT_HIDDEN_BY_ADMIN | restore a course its owner hid (`hiddenByAdmin` false) |
| 409 | COURSE_NOT_READY_TO_PUBLISH | restore, but `publishPolicy.isPublishable` is false (needs a chapter and a lesson with material) |
| 409 | COURSE_VERSION_CONFLICT | optimistic-lock failure on the flushed write |
| 503 | FEATURE_NOT_READY | only with the `UnavailableCourseApi` fallback |

**Logic (`CourseModerationService.changeVisibility`, `@Transactional`):**
1. Body validation (before the method proxy), then `@PreAuthorize`. 2. `CourseApi.changeVisibilityByAdmin` (`CourseApiAdapter`, `@Transactional`): `findByIdForUpdate` = `SELECT ... FOR UPDATE` on the course row (404 if absent). 3. Decide on the locked state: same status -> `changed=false`, except hiding a course that only its owner hid, which sets `hiddenByAdmin=true` and counts as a change; otherwise hide only from PUBLISHED (sets status HIDDEN, `hiddenByAdmin=true`); restore only from HIDDEN with `hiddenByAdmin=true` and a publishable course (sets PUBLISHED, clears flag, sets `publishedAt` if null); DRAFT target -> `INVALID_VISIBILITY_CHANGE`. 4. `saveAndFlush` (increments `version`). 5. If `changed`: `auditLog.record` `COURSE_HIDDEN`/`COURSE_RESTORED`, target `COURSE`, details `before` (the status read under the lock)/`after`. 6. If hidden: publish `AdminEvents.CourseHiddenByAdmin` (consumed by `InteractionEventListener` to notify the owner). No audit or event when `changed=false`.
**Backend techniques:** pessimistic row lock (`FOR UPDATE`) so concurrent admins/owner are serialized and only one audit entry/event results; optimistic `version` column so an owner's stale edit form conflicts; permission-based authorization (`@PreAuthorize`) on top of role; Spring Modulith event after commit; idempotency via `VisibilityChange.changed`. Known limit: a restore always publishes the course, even if its owner had hidden it before the administrator did (KNOWN_ISSUES).

### `GET /api/v1/admin/reports`
**Purpose:** List content (comment) reports by status, oldest first.
**Access:** role ADMIN (SecurityConfig; `requireAdmin`).
**Request**
- Query: `status` (`OPEN`|`RESOLVED`|`DISMISSED`, case-insensitive, default `OPEN`; invalid -> 400), `page`, `size`.
**Success response:** `200 OK`, `PagedModel<ContentReportView>`:

| field | type | note |
|---|---|---|
| id | UUID | report id |
| commentId | UUID | |
| commentExcerpt | string/null | first 200 chars of the comment; null if the comment row is gone |
| commentAuthorId, courseId, lessonId | UUID/null | from the comment; null if comment gone |
| reporterId | UUID | |
| reason | string | |
| status | string | `OPEN`, `RESOLVED`, `DISMISSED` |
| createdAt | ISO-8601 | |
| resolvedAt | ISO-8601/null | |

```json
{ "content": [ { "id": "00000000-0000-7000-8000-0000000000f1", "commentId": "00000000-0000-7000-8000-0000000000e1", "commentExcerpt": "text...", "commentAuthorId": "00000000-0000-7000-8000-000000000003", "courseId": "00000000-0000-7000-8000-0000000000c1", "lessonId": "00000000-0000-7000-8000-0000000000d1", "reporterId": "00000000-0000-7000-8000-000000000004", "reason": "Abuse", "status": "OPEN", "createdAt": "2026-01-01T00:00:00Z", "resolvedAt": null } ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 } }
```
**Errors:** 400 `VALIDATION_ERROR` (invalid `status`: `errors.status = "must be OPEN, RESOLVED or DISMISSED"`; non-numeric paging); 503 `FEATURE_NOT_READY` (no `ContentModeration` bean); 401/403 common.
**Logic:** 1. security + `requireAdmin`. 2. `ReportModerationService.list` (`readOnly`): default OPEN, normalise, validate. 3. `ContentModerationService.findReports` -> `ContentReportRepository.findByStatusOrderByCreatedAtAsc(status, pageable)` (oldest first for every status). 4. Per row, `toView` loads the comment (`comments.findById`) to fill excerpt/author/course/lesson (one extra read per row).
**Backend techniques:** `Page`/`PagedModel`; module boundary via `shared.contract.ContentModeration`.

### `GET /api/v1/admin/reports/{reportId}`
**Purpose:** Read one report.
**Access:** role ADMIN (SecurityConfig; `requireAdmin`).
**Request:** path `reportId` (UUID).
**Success response:** `200 OK`, `ContentReportView` (fields as in the list; same JSON object).
**Errors:** 400 `VALIDATION_ERROR` (bad UUID); 404 `REPORT_NOT_FOUND`; 503 `FEATURE_NOT_READY`; 401/403 common.
**Logic:** `ReportModerationService.get` (`readOnly`): `findReport(id)` -> `toView` or 404.

### `POST /api/v1/admin/reports/{reportId}/resolution`
**Purpose:** Decide an OPEN report: remove the comment (RESOLVED) or dismiss it (DISMISSED).
**Access:** role ADMIN (SecurityConfig; `requireAdmin`).
**Request**
- Path `reportId` (UUID). Body (`ResolveReportRequest`):

| field | type | required | validation/limits |
|---|---|---|---|
| decision | `REMOVE_CONTENT` \| `DISMISS` | yes | `@NotNull` |
| note | string | no | `@Size(max=500)`; stored as the audit reason (trimmed, blank -> null); `null` note is replaced by a default text in the user notification only |

```json
{ "decision": "REMOVE_CONTENT", "note": "Abusive language" }
```
**Success response:** `200 OK`, `ContentReportView` after the decision (`status` `RESOLVED` or `DISMISSED`, `resolvedAt` set).
**Errors:**

| HTTP | code | when |
|---|---|---|
| 400 | VALIDATION_ERROR | missing/invalid `decision`, note > 500, bad UUID |
| 404 | REPORT_NOT_FOUND | no such report |
| 409 | REPORT_ALREADY_RESOLVED | report is not OPEN, or another admin decided it concurrently (optimistic lock) |
| 503 | FEATURE_NOT_READY | no `ContentModeration` bean |

**Logic (`ReportModerationService.resolve`, `@Transactional`):**
1. Validation, `requireAdmin`. 2. `findReport` -> 404; status != OPEN -> 409 (message names the status). 3. `ContentModerationService.resolve` (joins the transaction): reload entity, re-check OPEN, `report.resolve(status, adminId, note, now)`, `saveAndFlush` (version check, `OptimisticLockingFailureException` -> 409 `REPORT_ALREADY_RESOLVED`; this fires before any side effect). 4. If REMOVE_CONTENT and the comment is still visible: `CommentRemovalService.remove` (comment, plus its visible replies when it is a top-level comment) and `notifyCommentRemoved`. 5. `notifyReportResolved`. 6. Back in admin: `auditLog.record` action `REPORT_RESOLVED` or `REPORT_DISMISSED`, target type `REPORT`, details `commentId`, `after`. Everything commits or rolls back together.
**Backend techniques:** optimistic locking (`content_reports.version`, V15) with an early flush so the loser causes no second removal/notification; single transaction across admin + interaction through a shared-kernel interface; audit in the same transaction.

### `GET /api/v1/admin/dashboard`
**Purpose:** Platform and per-course enrolment figures computed at request time.
**Access:** role ADMIN (SecurityConfig; `requireAdmin`).
**Request:** no params.
**Success response:** `200 OK`, `DashboardResponse`:

| field | type | note |
|---|---|---|
| generatedAt | ISO-8601 | `Clock.instant()` |
| figures.totalEnrolments | long | all enrolments, any status |
| figures.newEnrolmentsLast30Days | long | `enrolledAt` in [now-30d, now] |
| figures.completionsLast30Days | long | `completedAt` in [now-30d, now] |
| figures.activeLearnersLast7Days | long | distinct users with `lastAccessedAt >= now-7d` |
| figures.averageCompletionRate | double 0..1 | mean `completionRate` of PUBLISHED courses (with >= 1 enrolment), 4 decimals; 0 if none |
| courses[] | array | one per course with >= 1 enrolment, sorted by enrolments desc then courseId |
| courses[].courseId, title, status | UUID, string, string | title/status from `CourseApi.findCourses`; courses it does not return are omitted |
| courses[].enrolments, active, completed, dropped | long | counts by enrolment status |
| courses[].completionRate | double 0..1 | completed / total, rounded to 4 decimals |
| courses[].averageProgressPercent | int | rounded mean progress of non-DROPPED enrolments |

```json
{ "generatedAt": "2026-01-01T00:00:00Z", "figures": { "totalEnrolments": 10, "newEnrolmentsLast30Days": 4, "completionsLast30Days": 1, "activeLearnersLast7Days": 3, "averageCompletionRate": 0.1 },
  "courses": [ { "courseId": "00000000-0000-7000-8000-0000000000c1", "title": "Intro to Java", "status": "PUBLISHED", "enrolments": 10, "active": 8, "completed": 1, "dropped": 1, "completionRate": 0.1, "averageProgressPercent": 35 } ] }
```
**Errors:** 401/403 common; 503 `FEATURE_NOT_READY` only if `UnavailableCourseApi` is active and there is at least one course with enrolments (`findCourses` throws).
**Logic (`AdminStatisticsService`, class-level `@Transactional(readOnly=true)`):** 1. `LearningApi.platformStats(now)` (four count queries on `EnrolmentEntity`). 2. `LearningApi.allCourseStats()`: group-by query `(courseId, status, count)`, then per course load non-DROPPED enrolments and compute mean progress (N+1 per course; Unverified: cost at scale not measured). 3. `CourseApi.findCourses(ids)` (skipped if empty). 4. Filter out unknown courses, sort, map; average completion over PUBLISHED rows only.
**Backend techniques:** read-only transaction; aggregation across modules through public APIs only; injected `Clock` for testable time.

### `GET /api/v1/admin/audit-log`
**Purpose:** Read audit entries, newest first, optionally filtered by action and/or target id.
**Access:** role ADMIN (SecurityConfig; `requireAdmin`). Read-only (no write/delete endpoint).
**Request**
- Query: `action` (optional; trimmed, upper-cased; one of `ACCOUNT_LOCKED`, `ACCOUNT_UNLOCKED`, `COURSE_HIDDEN`, `COURSE_RESTORED`, `REPORT_RESOLVED`, `REPORT_DISMISSED`, `CATEGORY_CREATED`, `CATEGORY_VISIBILITY_CHANGED`), `targetId` (UUID, optional), `page`, `size`.
**Success response:** `200 OK`, `PagedModel<AuditEntryResponse>`:

| field | type | note |
|---|---|---|
| id | UUID | |
| occurredAt | ISO-8601 | |
| actorId | UUID | admin (or acting user) id |
| action | string | values above |
| targetType | string | `ACCOUNT`, `COURSE`, `REPORT`, `CATEGORY` |
| targetId | UUID | |
| reason | string/null | |
| details | object string->string | e.g. `before`/`after`, `commentId` |

```json
{ "content": [ { "id": "00000000-0000-7000-8000-0000000000a1", "occurredAt": "2026-01-01T00:00:00Z", "actorId": "00000000-0000-7000-8000-000000000009", "action": "ACCOUNT_LOCKED", "targetType": "ACCOUNT", "targetId": "00000000-0000-7000-8000-000000000001", "reason": "Repeated spam", "details": { "before": "ACTIVE", "after": "LOCKED" } } ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 } }
```
**Errors:** 400 `VALIDATION_ERROR` (unknown `action`: `errors.action = "must be one of ..."`; bad `targetId` UUID; non-numeric paging); 401/403 common.
**Logic (`AuditLogService.search`, `readOnly`):** 1. security + `requireAdmin`. 2. Validate action against `ACTIONS`. 3. Sort forced to `occurredAt desc, id desc`. 4. `AuditEntryRepository.findAll(Specification, pageable)` with equality predicates for action/targetId. 5. Map to `AuditEntryResponse` (`details` loaded eagerly from `audit_entry_details`).
**Backend techniques:** JPA `Specification` filtering; stable total ordering; entries are also written asynchronously from other modules by `AuditEventListener` (`@ApplicationModuleListener` on `shared.AuditEvent`, after the publisher commits, retried by Spring Modulith until it succeeds), so category actions appear here.

## Module: course

Source of truth: `course/controller/*`, `course/service/*`, `course/dto/*`, `shared/security/rbac/*`, `shared/security/SecurityConfig`, Flyway V3, V8, V9, V16, V18, V19, V21, V25. Base path `/api/v1` (verified in every `@RequestMapping`).

### Conventions shared by all course endpoints

- JSON bodies, UUID ids, timestamps are `java.time.Instant` serialised as ISO-8601 UTC (for example `2026-09-30T08:15:00Z`). Unverified: Jackson date settings were not read.
- Errors are RFC 9457 Problem Details: `type=about:blank`, `title`, `status`, `detail`, `instance`, plus `code`. Validation errors add `errors` (map field -> message). Mapping is in `shared/error/ApiExceptionHandler` (applies to package `course`) and `ApiException`/`CourseErrors`.
- Common errors, available on every endpoint unless marked public:

| HTTP | `code` | When |
|---|---|---|
| 401 | none (empty body, Spring Security) | Missing, invalid or expired bearer token (also on public routes if a bad token is sent: `BearerTokenAuthenticationFilter` runs first). `UNAUTHENTICATED` (ApiException) if the token subject is not a UUID. |
| 400 | `VALIDATION_ERROR` | Bean validation failure (`errors` map), unreadable JSON, or enum / UUID / number type mismatch in body, path or query (`Malformed request body or parameter`). |
| 403 | `ACCESS_DENIED` | `@PreAuthorize` authority missing (`ProblemAccessDeniedHandler`). |
| 409 | `CONCURRENT_UPDATE` | Fallback for any uncaught `OptimisticLockingFailureException` or `DataIntegrityViolationException`. |

- Order note: `@Valid` body validation (400) runs when arguments are bound, i.e. before the method-security check and before the service. So an invalid body gets 400 even for a caller who would later get 403.
- Course-scoped permissions (`course:update`, `course:content:update`, `course:content:read`, `course:visibility`, `course:team:manage`) are checked by `CourseAccess` -> `AccessPolicy` against `role_permissions` (V8, V25). Writing needs role `COURSE_ADMIN` (derived: `courses.instructor_id == caller`). A teaching assistant (row in `course_team_members`, role INSTRUCTOR) holds only `course:content:read` of these (besides `course:learners:read` and `discussion:moderate`), so it may read the outline and lesson material of the courses it assists and nothing else in this module. Otherwise: `403 COURSE_FORBIDDEN`; unknown course `404 COURSE_NOT_FOUND`.
- Platform permissions are JWT authorities built by `JwtPermissionAuthoritiesConverter`: every account gets `course:create` (role ACCOUNT); only role ADMIN gets `category:manage` (V8).
- Paging: `PageResponse` = `{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }`. `size < 1` becomes 20, `size > 50` becomes 50, negative `page` becomes 0.

---

### CategoryController (`/api/v1/categories`)

### `GET /api/v1/categories`
**Purpose:** List PUBLIC categories for the catalogue filter.
**Access:** public (exact route in `SecurityConfig.PUBLIC_GET_ENDPOINTS`).
**Request**
- No path, query or body parameters.

**Success response:** `200`, JSON array of `PublicCategoryResponse` (not paged), sorted by title ascending. It has no `createdBy`; the administrator endpoints return `CategoryResponse`, which adds that field.

| Field | Type | Notes |
|---|---|---|
| id | UUID | |
| title | string | |
| description | string or null | |
| status | enum `PUBLIC`/`PRIVATE` | always `PUBLIC` here |
| slug | string | |
| createdAt | ISO-8601 instant | |

```json
[{"id":"<uuid>","title":"Programming","description":null,"status":"PUBLIC","slug":"programming","createdAt":"2026-09-01T10:00:00Z"}]
```
**Errors:** common errors only (401 only with a bad token).
**Logic:**
1. `CategoryService.listCategories` (read-only transaction) calls `findAllByStatusOrderByTitleAsc(PUBLIC)`.
2. Maps each entity to `PublicCategoryResponse`.

**Backend techniques:** public catalogue query; exact-path permitAll (not `/courses/**`).

### `POST /api/v1/categories/add`
**Purpose:** Create a category (admin only).
**Access:** authority `category:manage` via `@PreAuthorize("hasAuthority('category:manage')")` (ADMIN role only). Not under `/admin/**`, so no extra `hasRole("ADMIN")` rule.
**Request**
- Body `CreateCategoryRequest`:

| Field | Type | Required | Validation |
|---|---|---|---|
| title | string | yes | `@NotBlank`, `@Size(max=200)`; trimmed when stored |
| description | string | no | `@Size(max=10000)`; trimmed; null stays null, blank stays `""` |
| status | enum `PUBLIC`/`PRIVATE` | yes | `@NotNull` |

```json
{"title":"Programming","description":"Software courses","status":"PUBLIC"}
```
**Success response:** `200 OK` (not 201, no `Location`), body `CategoryResponse` (fields as above plus `createdBy`, the administrator id) of the created row.
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Body invalid |
| 403 | `ACCESS_DENIED` | Caller lacks `category:manage` |
| 409 | `SLUG_CONFLICT` | Unique constraint `uk_categories_slug` hit by a concurrent request after the slug was chosen |

**Logic:**
1. Bean validation, then `@PreAuthorize`.
2. `CurrentUserProvider.requireUserId` gives the admin id.
3. `CategoryEntity.of(request)` builds the entity; `createdBy` = admin id.
4. `generateUniqueSlug`: `SlugUtils.slugify(title)` (strip Vietnamese diacritics, `d` for `đ`, non-alphanumerics to `-`, empty becomes `course`), truncated to 180, then `-2`, `-3`... while `existsBySlug`.
5. `saveAndFlush` inside try; a unique violation of `uk_categories_slug` becomes `SLUG_CONFLICT` (no retry), any other integrity error propagates (-> `CONCURRENT_UPDATE`).
6. Publishes `AuditEvent(adminId, "CATEGORY_CREATED", "CATEGORY", id, details {title, status})` inside the same transaction (class-level `@Transactional`), so the audit entry exists only if the create commits. Action allowed by V19 check constraint.

**Backend techniques:** slug generation with `SlugUtils` and `SLUG_CONFLICT` race handling via `ConstraintViolations.isUniqueViolationOf`; audit event published in-transaction (Modulith event, stored by the admin module).

### `PATCH /api/v1/categories/{categoryId}/visibility`
**Purpose:** Switch a category between PUBLIC and PRIVATE (categories are never deleted).
**Access:** authority `category:manage` (`@PreAuthorize`, ADMIN only).
**Request**
- Path: `categoryId` UUID.
- Body `ChangeCategoryVisibilityRequest`:

| Field | Type | Required | Validation |
|---|---|---|---|
| visibility | enum `PUBLIC`/`PRIVATE` | yes | `@NotNull` |

```json
{"visibility":"PRIVATE"}
```
**Success response:** `200`, `CategoryResponse` with the new `status` (same body table as above).
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Missing/invalid `visibility`, malformed UUID |
| 403 | `ACCESS_DENIED` | Lacks `category:manage` |
| 404 | `CATEGORY_NOT_FOUND` | Unknown id |

**Logic:**
1. Validation, `@PreAuthorize`.
2. `findByIdForUpdate` (`SELECT ... FOR UPDATE`, waits for in-flight course create/move holding the category `FOR SHARE`); missing -> 404.
3. If target equals current status: return the current category (idempotent, 200, no write, no audit).
4. Otherwise set status, save, publish `AuditEvent("CATEGORY_VISIBILITY_CHANGED", "CATEGORY", id, {from, to})` in the same transaction.
5. Courses already using the category keep their status. While it is PRIVATE they are left out of the public catalogue (list and detail) and take no new enrolment; learners already enrolled keep their access.

**Backend techniques:** pessimistic locking (`PESSIMISTIC_WRITE` here, `PESSIMISTIC_READ` = `FOR SHARE` in course create/move) so a later assignment sees PRIVATE and is refused; audit event in-transaction.

---

### AdminCategoryController (`/api/v1/admin/categories`)

### `GET /api/v1/admin/categories`
**Purpose:** Page through all categories, PUBLIC and PRIVATE, so a hidden one can be found and restored.
**Access:** role ADMIN (`SecurityConfig`: `/api/v1/admin/**` -> `hasRole("ADMIN")`) and authority `category:manage` (`@PreAuthorize`).
**Request**
- Query: `visibility` enum `PUBLIC`/`PRIVATE`, optional, default none (both); `page` int default 0; `size` int default 20, clamped 1..50 (invalid -> 20, >50 -> 50).

**Success response:** `200`, `PageResponse<CategoryResponse>` sorted by title asc, then id asc.
```json
{"content":[{"id":"<uuid>","title":"Programming","description":null,"status":"PRIVATE","slug":"programming","createdAt":"2026-09-01T10:00:00Z","createdBy":"<uuid>"}],"page":{"size":20,"number":0,"totalElements":1,"totalPages":1}}
```
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `visibility` not PUBLIC/PRIVATE, non-numeric page/size |
| 403 | `ACCESS_DENIED` | Not ADMIN or lacks `category:manage` (the URL rule is also answered by the shared `ProblemAccessDeniedHandler`) |

**Logic:**
1. URL rule `hasRole("ADMIN")`, then `@PreAuthorize`.
2. `CategoryService.listAllForAdmin` (read-only): page request sorted `title asc, id asc`.
3. `visibility == null` -> `findAll(pageable)`, else `findAllByStatus`.
4. Map to `CategoryResponse`.

**Backend techniques:** Spring Data paging with stable two-key sort.

---

### CatalogController (`/api/v1/courses`)

### `GET /api/v1/courses`
**Purpose:** Browse and search PUBLISHED courses (UC-CRS-01).
**Access:** public (exact route in `PUBLIC_GET_ENDPOINTS`).
**Request**
- Query: `keyword` string, optional (title or description contains, case-insensitive; `%`, `_`, `\` escaped; blank ignored); `categoryId` UUID, optional; `level` enum `BEGINNER`/`INTERMEDIATE`/`ADVANCED`, optional; `sort` enum `NEWEST` (default, `publishedAt` desc) or `LATEST` (`publishedAt` asc); `page` default 0; `size` default 20, max 50.

**Success response:** `200`, `PageResponse<CourseSummary>`.

| Field | Type |
|---|---|
| id | UUID |
| slug | string |
| title | string |
| thumbnailUrl | string or null |
| categoryName | string (category title) |
| level | enum |

```json
{"content":[{"id":"<uuid>","slug":"java-programming","title":"Java Programming","thumbnailUrl":null,"categoryName":"Programming","level":"INTERMEDIATE"}],"page":{"size":20,"number":0,"totalElements":1,"totalPages":1}}
```
**Errors:** `400 VALIDATION_ERROR` for an invalid `level`/`sort`/`categoryId`/number; common 401 only with a bad token.
**Logic:**
1. `CatalogService.search` (read-only) builds `PageRequest` with the sort plus `id asc` as tie-breaker.
2. `CourseSpecification.byFilter(filter, PUBLISHED)`: `status = PUBLISHED` AND optional keyword (lower(title) or lower(description) LIKE) AND optional `category.id` AND optional `level`.
3. `courseRepository.findAll(spec, pageable)` with `@EntityGraph(category)`, mapped by `CourseMapper.toSummary`.
4. Courses whose category is PRIVATE are excluded (`CourseSpecification.inPublicCategory`).

**Backend techniques:** JPA Specification for dynamic public catalogue query; entity graph to avoid N+1 on category.

### `GET /api/v1/courses/{slug}`
**Purpose:** Public detail of one PUBLISHED course with outline (UC-CRS-02).
**Access:** public (`/api/v1/courses/{slug}` matches one segment only).
**Request**
- Path: `slug` string.

**Success response:** `200`, `CourseDetail`. Lesson `contentUrl` and `content` are not exposed.

| Field | Type | Notes |
|---|---|---|
| id, slug, title | UUID, string, string | |
| subTitle | string or null | JSON name is `subTitle` (capital T) |
| thumbnailUrl, description, requirements | string or null | |
| categorySlug, categoryName | string | category slug and title |
| level | enum | |
| status | enum | always `PUBLISHED` |
| instructorId | UUID | owner id |
| instructorName | string or null | owner display name; null when the account was deleted |
| publishedAt, updatedAt | instant | |
| sections | array | `{id, title, description, position, lessons[]}`; lesson `{id, title, description, contentType, durationSeconds, position}` |

```json
{"id":"<uuid>","slug":"java-programming","title":"Java Programming","subTitle":null,"thumbnailUrl":null,"description":"...","requirements":null,"categorySlug":"programming","categoryName":"Programming","level":"INTERMEDIATE","status":"PUBLISHED","instructorId":"<uuid>","instructorName":"Taylor Nguyen","publishedAt":"2026-09-01T10:00:00Z","updatedAt":"2026-10-01T08:30:00Z","sections":[{"id":"<uuid>","title":"Intro","description":null,"position":1,"lessons":[{"id":"<uuid>","title":"JDK","description":null,"contentType":"VIDEO","durationSeconds":600,"position":1}]}]}
```
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 404 | `COURSE_NOT_FOUND` | No course with this slug, status PUBLISHED and a PUBLIC category (the other cases are indistinguishable from missing) |

**Logic:**
1. `findBySlugAndStatus(slug, PUBLISHED)` with a PUBLIC category, or 404.
2. Load sections by position, then all lessons of the course (`findForCourse`, ordered by section then lesson position).
3. `UserApi.displayNames` supplies the instructor's display name (null for a deleted account).
4. `CourseMapper.toDetail` groups lessons under sections.

**Backend techniques:** public catalogue read, material URLs deliberately omitted from the public DTO, cross-module read through the User public API.

---

### InstructorCourseController (`/api/v1/instructor/courses`)

`CourseResponse` (used by create/get/update/visibility):

| Field | Type | Notes |
|---|---|---|
| id | UUID | |
| title, subtitle, slug | string | subtitle may be null |
| description, requirements, thumbnailUrl | string or null | |
| level | enum `BEGINNER`/`INTERMEDIATE`/`ADVANCED` | |
| status | enum `DRAFT`/`PUBLISHED`/`HIDDEN` | |
| categoryId, categoryTitle | UUID, string | |
| instructorId | UUID | owner |
| createdAt, updatedAt, publishedAt | instant | publishedAt null until first publish |
| version | long | send back as `expectedVersion` |
| hiddenByAdmin | boolean | true while an administrator keeps it hidden |

### `GET /api/v1/instructor/courses`
**Purpose:** List the caller's own courses (FR-CRS-12).
**Access:** authority `course:create` (`@PreAuthorize`, held by every account). Scope is limited to `instructor_id = caller`; courses where the caller is only a teaching assistant are not listed.
**Request**
- Query: `q` string optional (title/description contains, case-insensitive); `status` enum `DRAFT`/`PUBLISHED`/`HIDDEN` optional; `page` default 0; `size` default 20, max 50.

**Success response:** `200`, `PageResponse<InstructorCourseItem>`: `id, title, slug, thumbnailUrl, level, status, categoryName, createdAt, updatedAt, publishedAt`.
```json
{"content":[{"id":"<uuid>","title":"Java","slug":"java","thumbnailUrl":null,"level":"BEGINNER","status":"DRAFT","categoryName":"Programming","createdAt":"2026-08-01T09:00:00Z","updatedAt":"2026-10-01T08:30:00Z","publishedAt":null}],"page":{"size":20,"number":0,"totalElements":1,"totalPages":1}}
```
**Errors:** `400 VALIDATION_ERROR` (bad `status` or numbers), `403 ACCESS_DENIED`, common 401.
**Logic:**
1. `@PreAuthorize`, then user id from the token.
2. `CourseSpecification.byInstructor(id, q, status)`.
3. Sort `updatedAt desc, id desc`; map with `CourseMapper.toInstructorItem`.

**Backend techniques:** JPA Specification; owner scoping in the query.

### `POST /api/v1/instructor/courses`
**Purpose:** Create a DRAFT course owned by the caller (FR-CRS-05).
**Access:** authority `course:create`.
**Request**
- Body `CreateCourseRequest`:

| Field | Type | Required | Validation |
|---|---|---|---|
| title | string | yes | `@NotBlank`, max 200, trimmed |
| subtitle | string | no | max 200 (stored as sent, not trimmed) |
| description | string | no | max 10000 (stored as sent) |
| level | enum | yes | `@NotNull` |
| requirements | string | no | max 5000 |
| thumbnailUrl | string | no | max 500; if not blank must be absolute http/https URL with host, no user info, port <= 65535 (`HttpUrls.isHttpUrl`); blank -> null |
| categoryId | UUID | yes | `@NotNull`; category must exist and be PUBLIC |

```json
{"title":"Java Programming","subtitle":null,"description":"...","level":"BEGINNER","requirements":null,"thumbnailUrl":"https://example.com/t.jpg","categoryId":"<uuid>"}
```
**Success response:** `201 Created`, header `Location: <request-url>/{id}` (points to `GET /instructor/courses/{id}`), body `CourseResponse` with `status=DRAFT`, `version=0`, `hiddenByAdmin=false`.
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Bean validation; `thumbnailUrl` not an http(s) URL (`errors.thumbnailUrl`); category not PUBLIC (`errors.categoryId` = "Category is not available") |
| 403 | `ACCESS_DENIED` | Lacks `course:create` |
| 404 | `CATEGORY_NOT_FOUND` | Unknown `categoryId` |
| 409 | `SLUG_CONFLICT` | Concurrent insert of the same slug (`uk_courses_slug`); client may retry |

**Logic:**
1. Bean validation, `@PreAuthorize`.
2. Re-check title and level non-null; validate thumbnail URL.
3. `findByIdForShare(categoryId)` (`FOR SHARE`); 404 if missing; 400 if status is not PUBLIC.
4. `CourseMapper.toEntity`; set category, `instructorId` = caller, status DRAFT.
5. Unique slug: `slugify(title)`, cut to 180, append `-2`, `-3`... while `existsBySlug`.
6. `saveAndFlush` inside try; unique violation of `uk_courses_slug` -> `SLUG_CONFLICT`, other integrity errors propagate. Whole method is one transaction.

**Backend techniques:** slug generation and `SLUG_CONFLICT`; category `FOR SHARE` lock ordered against admin PRIVATE switch (lock order Course -> Category); `@Version` starts at 0; thumbnail URL validation (`HttpUrls`, see V18 which nulled legacy invalid thumbnails).

### `GET /api/v1/instructor/courses/{courseId}`
**Purpose:** Read a course for the instructor editor.
**Access:** course permission `course:update` in this course (`CourseAccess.requirePermission`): owner only with the default matrix. No platform authority is required.
**Request**
- Path: `courseId` UUID.

**Success response:** `200`, `CourseResponse`.
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 403 | `COURSE_FORBIDDEN` | Caller is not the owner (assistants included) |
| 404 | `COURSE_NOT_FOUND` | Unknown id |

**Logic:**
1. Read-only transaction; `findById` or 404.
2. `CourseAccess.rolesOf`: owner -> COURSE_ADMIN, else team row -> INSTRUCTOR, else none; `AccessPolicy.allows(.., COURSE_UPDATE)` or 403.
3. Map to `CourseResponse` (no lock).

**Backend techniques:** RBAC through `CourseAccess` / `AccessPolicy` / `role_permissions`.

### `PATCH /api/v1/instructor/courses/{courseId}`
**Purpose:** Edit course information (FR-CRS-06); slug never changes.
**Access:** course permission `course:update` (owner), enforced in `CourseAccess.requirePermissionForUpdate`.
**Request**
- Path: `courseId` UUID.
- Body `UpdateCourseRequest` (null = keep current; empty/blank string on a nullable text field clears it):

| Field | Type | Required | Validation |
|---|---|---|---|
| title | string | no | max 200; if present must not be blank (trimmed) |
| subtitle | string | no | max 200; blank -> null |
| description | string | no | max 10000; blank -> null |
| level | enum | no | |
| requirements | string | no | max 5000; blank -> null |
| thumbnailUrl | string | no | max 500; non-blank must pass `HttpUrls.isHttpUrl`; blank -> null |
| categoryId | UUID | no | if different from the current one, target must exist and be PUBLIC; same id is always accepted |
| expectedVersion | long | yes | `@NotNull`; must equal stored `version` |

```json
{"title":"New title","requirements":"","categoryId":"<uuid>","expectedVersion":3}
```
**Success response:** `200`, `CourseResponse` with the incremented `version` (unchanged if nothing really changed).
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Bean validation; blank `title`; bad `thumbnailUrl`; target category not PUBLIC |
| 403 | `COURSE_FORBIDDEN` | Not owner |
| 404 | `COURSE_NOT_FOUND` / `CATEGORY_NOT_FOUND` | Unknown course / unknown target category |
| 409 | `COURSE_VERSION_CONFLICT` | `expectedVersion` differs from stored version, or Hibernate optimistic failure at flush |

**Logic:**
1. Bean validation (incl. `expectedVersion` non-null).
2. `findByIdForUpdate` (`FOR UPDATE`), then permission check (lock first, check after); 404/403.
3. Compare `expectedVersion` with `course.version` -> `COURSE_VERSION_CONFLICT`.
4. Apply fields in order: title, subtitle, description, requirements, thumbnailUrl (validated), category (only if changed; `FOR SHARE`), level.
5. `saveAndFlush` so the new version is on the entity; `ObjectOptimisticLockingFailureException` -> `COURSE_VERSION_CONFLICT`.
6. Status is not checked: editing metadata is allowed in any status (including PUBLISHED, HIDDEN, hidden by admin).

**Backend techniques:** optimistic locking with `@Version` + `expectedVersion`, combined with a pessimistic row lock (lock order Course -> Category); same status-agnostic edit rule.

### `PATCH /api/v1/instructor/courses/{courseId}/visibility`
**Purpose:** Publish, hide or re-publish a course (FR-CRS-11).
**Access:** course permission `course:visibility` (owner), via `requirePermissionForUpdate`.
**Request**
- Path: `courseId` UUID.
- Body `ChangeCourseVisibilityRequest`:

| Field | Type | Required | Validation |
|---|---|---|---|
| visibility | enum `DRAFT`/`PUBLISHED`/`HIDDEN` (parsed as `CourseStatus`) | yes | `@NotNull`; only `PUBLISHED` and `HIDDEN` accepted by the service |
| expectedVersion | long | yes | `@NotNull` |

```json
{"visibility":"PUBLISHED","expectedVersion":3}
```
**Success response:** `200`, `CourseResponse` (status, `publishedAt` set on the first publish only, new `version`). Asking for the current status returns the course unchanged.
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Missing field, unknown enum value |
| 403 | `COURSE_FORBIDDEN` | Not owner |
| 404 | `COURSE_NOT_FOUND` | Unknown id |
| 409 | `COURSE_VERSION_CONFLICT` | Stale `expectedVersion` |
| 409 | `INVALID_VISIBILITY_CHANGE` | Target `DRAFT`; hide when not PUBLISHED (DRAFT -> HIDDEN); publish from PUBLISHED is a no-op, not an error |
| 409 | `COURSE_HIDDEN_BY_ADMIN` | `hiddenByAdmin` is true and target differs from current status |
| 409 | `COURSE_NOT_READY_TO_PUBLISH` | Publishing without >= 1 section and >= 1 lesson with material |

**Logic:**
1. Bean validation.
2. `FOR UPDATE` load + `course:visibility` check.
3. Version check -> 409.
4. Reject targets other than PUBLISHED/HIDDEN (`INVALID_VISIBILITY_CHANGE`).
5. If `hiddenByAdmin` and target != current -> `COURSE_HIDDEN_BY_ADMIN`.
6. If target == current -> return current course (no write).
7. HIDDEN target: only from PUBLISHED. PUBLISHED target: only from DRAFT or HIDDEN, and `CoursePublishPolicy.isPublishable` (section count > 0 and lessons with non-empty `contentUrl` or `content` > 0); set `publishedAt = now` if null.
8. `saveAndFlush` (version bump). No event or audit is published on this owner path.

**Backend techniques:** optimistic + pessimistic locking; publish validation in `CoursePublishPolicy` (shared with admin restore in `CourseApiAdapter`); hidden-by-admin rule (flag from V9). The publish lock also serialises against content writes, which take the same course lock and require DRAFT.

---

### CourseTeamController (`/api/v1/instructor/courses/{courseId}/team`)

All four endpoints need course permission `course:team:manage` (owner only; assistants get 403). Teaching assistants live in `course_team_members`; the owner stays in `courses.instructor_id` and is never a member row. Max members: property `app.course.team.max-members`, default 20 (value < 1 falls back to 20).

`CourseTeamMemberResponse`: `userId` UUID, `canGrade` boolean, `addedBy` UUID, `addedAt` instant, `displayName` and `username` (null when the account was deleted). The email address is not returned.

### `GET /api/v1/instructor/courses/{courseId}/team`
**Purpose:** Show the owner and the teaching assistants.
**Access:** `course:team:manage` via `CourseAccess.requirePermission` (no lock).
**Request**
- Path: `courseId` UUID.

**Success response:** `200`, `CourseTeamResponse`: `courseId`, `ownerId`, `members[]` ordered by `addedAt` asc (assistants only).
```json
{"courseId":"<uuid>","ownerId":"<uuid>","members":[{"userId":"<uuid>","canGrade":true,"addedBy":"<uuid>","addedAt":"2026-10-01T08:30:00Z","displayName":"Demo Assistant","username":"demo.assistant"}]}
```
**Errors:** `403 COURSE_FORBIDDEN` (not owner), `404 COURSE_NOT_FOUND`, plus common.
**Logic:**
1. Read-only transaction; load course (404), check permission (403).
2. `findByCourseIdOrderByAddedAtAsc`; one `UserApi.summaries` call names the whole team.

**Backend techniques:** RBAC via `CourseAccess`.

### `POST /api/v1/instructor/courses/{courseId}/team`
**Purpose:** Add an active account as teaching assistant.
**Access:** `course:team:manage` via `requirePermissionForUpdate` (course row lock).
**Request**
- Path: `courseId` UUID.
- Body `AddCourseTeamMemberRequest`:

| Field | Type | Required | Validation |
|---|---|---|---|
| userId | UUID | one of three | exactly one of `userId`, `email`, `username` |
| email | string | one of three | exact (case-sensitive) match, trimmed |
| username | string | one of three | case-insensitive match, trimmed |
| canGrade | boolean | no | null is treated as false |

```json
{"username":"demo.assistant","canGrade":false}
```
**Success response:** `201 Created` (no `Location` header), body `CourseTeamMemberResponse`.
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | None or more than one of `userId`, `email`, `username` (`errors.userId`) |
| 400 | `TEAM_USER_NOT_AVAILABLE` | No such account, or it is not ACTIVE (same answer for both; `errors` is keyed by the field that named the account) |
| 403 | `COURSE_FORBIDDEN` | Not owner |
| 404 | `COURSE_NOT_FOUND` | Unknown course |
| 409 | `CANNOT_ADD_OWNER` | the account is the owner |
| 409 | `TEAM_USER_ENROLLED` | a learner of this course, including one who completed it (ACTIVE or COMPLETED enrolment), cannot be added as an assistant |
| 409 | `COURSE_TEAM_MEMBER_EXISTS` | Already a member (pre-check or unique `uk_course_team_member` at insert) |
| 409 | `COURSE_TEAM_LIMIT_REACHED` | Member count >= max |

**Logic:**
1. Bean validation.
2. `FOR UPDATE` on the course row, permission check (404/403).
3. Resolve the account (`UserApi.findUserId` for email or username), then owner check and duplicate check (`existsByCourseIdAndUserId`).
4. `UserApi.isActive(userId)`, then `CourseEnrolmentCheck.isEnrolled` (interface declared by `course`, implemented by `learning`, so there is no dependency cycle). Enrolment takes a shared lock on the course row, so it cannot slip in between this check and the commit.
5. `countByCourseId >= maxMembers` -> limit error (checked after the account check).
6. `saveAndFlush` new `CourseTeamMember(courseId, userId, canGrade, addedBy=owner)`; a unique violation of `uk_course_team_member` -> `COURSE_TEAM_MEMBER_EXISTS`, other integrity errors propagate.

**Backend techniques:** course-row lock serialises count-then-insert; cross-module call through `UserApi`; constraint-name check via `ConstraintViolations`. FK `fk_course_team_user` to users exists in V3 (not a JPA association).

### `PATCH /api/v1/instructor/courses/{courseId}/team/{userId}`
**Purpose:** Change the grading flag of one assistant.
**Access:** `course:team:manage` via `requirePermissionForUpdate`.
**Request**
- Path: `courseId`, `userId` UUIDs.
- Body `UpdateCourseTeamMemberRequest`: `canGrade` boolean, required (`@NotNull`).

```json
{"canGrade":true}
```
**Success response:** `200`, `CourseTeamMemberResponse`.
**Errors:**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `canGrade` missing |
| 403 | `COURSE_FORBIDDEN` | Not owner |
| 404 | `COURSE_NOT_FOUND` / `COURSE_TEAM_MEMBER_NOT_FOUND` | Unknown course / user is not a member |
| 409 | `CANNOT_CHANGE_OWNER_PERMISSION` | `userId` is the owner |

**Logic:**
1. Validation; lock + permission.
2. Owner check, then member lookup (`findByCourseIdAndUserId`).
3. Set `canGrade`, save; idempotent when the value is unchanged.

**Backend techniques:** same course lock as add/remove so changes are ordered.

### `DELETE /api/v1/instructor/courses/{courseId}/team/{userId}`
**Purpose:** Remove a teaching assistant.
**Access:** `course:team:manage` via `requirePermissionForUpdate`.
**Request**
- Path: `courseId`, `userId` UUIDs. No body.

**Success response:** `204 No Content`.
**Errors:** `403 COURSE_FORBIDDEN`; `404 COURSE_NOT_FOUND` or `COURSE_TEAM_MEMBER_NOT_FOUND`; `409 CANNOT_REMOVE_OWNER` (`userId` is the owner); common.
**Logic:**
1. Lock + permission.
2. Owner check, then member lookup (404 if absent, so a repeated delete returns 404, not 204).
3. Delete row. No event is published.

**Backend techniques:** course-row lock (a removal frees a place only after a running add finished counting).

---

### AssistedCourseController (`/api/v1/instructor/assisted-courses`)

### `GET /api/v1/instructor/assisted-courses`
**Purpose:** "Courses you assist": the caller's own teaching-assistant memberships, newest first.
**Access:** authenticated. No permission gate: the list is filtered by the caller's user id.
**Request**
- Query: `page` (default 0), `size` (default 20, max 50).

**Success response:** `200`, `PageResponse<AssistedCourseItem>`: `courseId`, `title`, `slug`, `thumbnailUrl`, `status` (DRAFT/PUBLISHED/HIDDEN), `categoryName`, `ownerName` (null when the owner account was deleted), `canGrade`, `addedAt`.
```json
{"content":[{"courseId":"<uuid>","title":"Java Programming","slug":"java-programming","thumbnailUrl":null,"status":"DRAFT","categoryName":"Programming","ownerName":"Demo Owner","canGrade":true,"addedAt":"2026-10-01T08:30:00Z"}],"page":{"size":20,"number":0,"totalElements":1,"totalPages":1}}
```
**Errors:** common only (401).
**Logic:**
1. Read-only transaction; page of `course_team_members` rows of the caller ordered by `added_at` DESC, id DESC.
2. One query for the courses of the page and one `UserApi.displayNames` call for the owners.

**Backend techniques:** batched lookups instead of N+1.

---

### InstructorContentController (`/api/v1/instructor/courses/{courseId}/sections`)

Shared rules:
- Reading needs `course:content:read` (owner and teaching assistants); writing needs `course:content:update` (owner only). Reads use `requirePermission`; every write uses `lockDraftCourse` = `requirePermissionForUpdate` (`FOR UPDATE` on the course row) then `requireDraft`.
- Writes are refused with `409 COURSE_CONTENT_LOCKED` unless the course status is DRAFT (PUBLISHED and HIDDEN freeze the structure). Reading is allowed in any status.
- Content writes do not touch the course `version`, so they do not invalidate an editor's `expectedVersion`.
- Common error rows for this group: `403 COURSE_FORBIDDEN` (not the owner; for reads, neither owner nor assistant), `404 COURSE_NOT_FOUND`, `409 COURSE_CONTENT_LOCKED` (writes only).
- `SectionResponse`: `id, title, description, position (int, 1-based), lessons[]`. `LessonResponse`: `id, title, description, contentType (VIDEO/TEXT/DOCUMENT/SLIDES), contentUrl, content, durationSeconds, position`. Both return material (`contentUrl`, `content`) to the editor.
- Lesson material rules (`validateMaterial`, run on the final state): `contentUrl` if present must pass `HttpUrls.isHttpUrl`; VIDEO needs `contentUrl` and `durationSeconds >= 1`; TEXT needs non-blank `content`; DOCUMENT and SLIDES need `contentUrl`. Violations are `400 VALIDATION_ERROR` with `errors.<field>`.

### `GET /api/v1/instructor/courses/{courseId}/sections`
**Purpose:** List all chapters with their lessons for the editor.
**Access:** `course:content:read` via `requirePermission` (no lock): owner and teaching assistants.
**Request**
- Path: `courseId` UUID.

**Success response:** `200`, array of `SectionResponse` ordered by `position`, lessons ordered by position.
```json
[{"id":"<uuid>","title":"Intro","description":null,"position":1,"lessons":[{"id":"<uuid>","title":"JDK","description":null,"contentType":"VIDEO","contentUrl":"https://cdn.example.com/v.mp4","content":null,"durationSeconds":600,"position":1}]}]
```
**Errors:** `403 COURSE_FORBIDDEN`, `404 COURSE_NOT_FOUND`, common.
**Logic:**
1. Read-only transaction; permission check.
2. `findByCourseIdOrderByPositionAsc` for sections, `findForCourse` (join fetch) for all lessons; group by section id.

**Backend techniques:** two queries instead of N+1.

### `POST /api/v1/instructor/courses/{courseId}/sections`
**Purpose:** Append a chapter.
**Access:** `course:content:update`, draft-locked write.
**Request**
- Path: `courseId` UUID.
- Body `CreateSectionRequest`:

| Field | Type | Required | Validation |
|---|---|---|---|
| title | string | yes | `@NotBlank`, max 200, trimmed |
| description | string | no | max 10000; blank -> null |

```json
{"title":"Chapter 2","description":"Syntax"}
```
**Success response:** `201 Created`, `Location: <request-url>/{sectionId}`, body `SectionResponse` with `lessons: []`.
**Errors:** `400 VALIDATION_ERROR`; plus shared rows (403, 404 course, 409 locked).
**Logic:**
1. Bean validation.
2. Lock course, permission, DRAFT check.
3. `position = max(position) + 1` (`findMaxPosition`, 0 when none), save.

**Backend techniques:** course-row lock makes max+1 safe against `uk_sections_course_position (course_id, position)`.

### `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}`
**Purpose:** Edit chapter title or description.
**Access:** `course:content:update`, draft-locked write.
**Request**
- Path: `courseId`, `sectionId` UUIDs.
- Body `UpdateSectionRequest` (all optional, null keeps): `title` string max 200, must not be blank if sent (trimmed); `description` string max 10000, blank clears.

```json
{"title":"Renamed","description":""}
```
**Success response:** `200`, `SectionResponse` including its lessons.
**Errors:** `400 VALIDATION_ERROR` (blank title); `404 SECTION_NOT_FOUND` (section not in this course); plus shared rows.
**Logic:**
1. Validation; lock, permission, DRAFT.
2. `findByIdAndCourseId` (section must belong to the course in the path).
3. Apply title/description, save, load lessons of the section.

**Backend techniques:** path-scoped lookup prevents cross-course access by id.

### `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}`
**Purpose:** Delete an empty chapter.
**Access:** `course:content:update`, draft-locked write.
**Request**
- Path: `courseId`, `sectionId` UUIDs.

**Success response:** `204 No Content`.
**Errors:** `404 SECTION_NOT_FOUND`; `409 SECTION_NOT_EMPTY` (it still has lessons); plus shared rows.
**Logic:**
1. Lock, permission, DRAFT.
2. Section lookup in course (404).
3. `countBySectionId > 0` -> 409.
4. Delete the section. Remaining sections are not renumbered (positions may have gaps).

**Backend techniques:** none beyond the course lock.

### `PUT /api/v1/instructor/courses/{courseId}/sections/order`
**Purpose:** Reorder all chapters.
**Access:** `course:content:update`, draft-locked write.
**Request**
- Path: `courseId` UUID.
- Body `ReorderRequest`: `ids` UUID[], required, `@NotEmpty`, no null elements; must contain every section id of the course exactly once.

```json
{"ids":["<section-2>","<section-1>"]}
```
**Success response:** `200`, array of `SectionResponse` in the new order (with lessons), positions 1..n.
**Errors:** `400 VALIDATION_ERROR` (empty list, null element, `errors.ids` = "must contain every id exactly once" for a missing, extra or duplicate id); plus shared rows.
**Logic:**
1. Validation; lock, permission, DRAFT.
2. Load current sections; `requireExactOrder` compares id sets and size.
3. Add `REORDER_OFFSET` (1,000,000) to every position and flush.
4. Set positions `1..n` in request order and flush.
5. Re-read and return the outline.

**Backend techniques:** two-phase position rewrite with an offset to avoid unique-key clashes on `uk_sections_course_position`, all in one transaction.

### `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons`
**Purpose:** Append a lesson to a chapter.
**Access:** `course:content:update`, draft-locked write.
**Request**
- Path: `courseId`, `sectionId` UUIDs.
- Body `CreateLessonRequest`:

| Field | Type | Required | Validation |
|---|---|---|---|
| title | string | yes | `@NotBlank`, max 200, trimmed |
| description | string | no | max 10000; blank -> null |
| contentType | enum `VIDEO`/`TEXT`/`DOCUMENT`/`SLIDES` | yes | `@NotNull` |
| contentUrl | string | by type | max 500; trimmed, blank -> null; http(s) rule above |
| content | string | by type | max 100000; blank -> null, not trimmed |
| durationSeconds | int | VIDEO | `@Min(1)` |

```json
{"title":"Install JDK","contentType":"VIDEO","contentUrl":"https://cdn.example.com/v.mp4","durationSeconds":600}
```
**Success response:** `201 Created`, `Location: <request-url>/{lessonId}`, body `LessonResponse`.
**Errors:** `400 VALIDATION_ERROR` (bean or material rules); `404 SECTION_NOT_FOUND`; plus shared rows.
**Logic:**
1. Validation; lock, permission, DRAFT.
2. Section lookup in course (404).
3. Build lesson, `position = max in section + 1`.
4. `validateMaterial`, then save.

**Backend techniques:** course lock protects max+1 against `uk_lessons_section_position`; lock order Course -> Section -> Lesson.

### `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}`
**Purpose:** Edit a lesson; `contentType` cannot be changed.
**Access:** `course:content:update`, draft-locked write.
**Request**
- Path: `courseId`, `sectionId`, `lessonId` UUIDs.
- Body `UpdateLessonRequest` (all optional): `title` max 200, not blank if sent; `description` max 10000; `contentUrl` max 500; `content` max 100000; `durationSeconds` `@Min(1)`. Null keeps the stored value; a blank string clears `description`, `contentUrl` or `content`, but the final state must still satisfy the type rules.

```json
{"title":"New name","durationSeconds":720}
```
**Success response:** `200`, `LessonResponse`.
**Errors:** `400 VALIDATION_ERROR`; `404 SECTION_NOT_FOUND` / `LESSON_NOT_FOUND` (lesson not in that section); plus shared rows.
**Logic:**
1. Validation; lock, permission, DRAFT.
2. Section lookup in course, lesson lookup in section.
3. Merge request into stored values in local variables; blank title -> 400.
4. `validateMaterial` on the merged state with the stored `contentType`.
5. Only then write to the entity and save (a rejected patch leaves nothing half-applied).

**Backend techniques:** validate-then-apply merge patch.

### `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}`
**Purpose:** Delete a lesson.
**Access:** `course:content:update`, draft-locked write.
**Request**
- Path: `courseId`, `sectionId`, `lessonId` UUIDs.

**Success response:** `204 No Content`.
**Errors:** `404 SECTION_NOT_FOUND` / `LESSON_NOT_FOUND`; plus shared rows.
**Logic:**
1. Lock, permission, DRAFT.
2. Section lookup in course, lesson lookup in section.
3. Delete lesson; remaining positions are not renumbered. A lesson with comments can be deleted (V25 dropped the cross-module foreign key): the comment rows are kept, are no longer listed because the lesson is gone, and stay reachable for reports and moderation by comment id.

**Backend techniques:** none beyond the course lock.

### `PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order`
**Purpose:** Reorder the lessons of one chapter.
**Access:** `course:content:update`, draft-locked write.
**Request**
- Path: `courseId`, `sectionId` UUIDs.
- Body `ReorderRequest`: `ids` UUID[], `@NotEmpty`, every lesson id of the section exactly once.

```json
{"ids":["<lesson-3>","<lesson-1>","<lesson-2>"]}
```
**Success response:** `200`, array of `LessonResponse` in request order, positions 1..n.
**Errors:** `400 VALIDATION_ERROR` (as for section reorder, `errors.ids`); `404 SECTION_NOT_FOUND`; plus shared rows.
**Logic:**
1. Validation; lock, permission, DRAFT.
2. Section lookup in course (404).
3. `requireExactOrder` against the section's lessons.
4. Offset positions by 1,000,000 and flush, then assign 1..n and flush.
5. Return lessons mapped in request order.

**Backend techniques:** offset two-phase rewrite for `uk_lessons_section_position`; lock order Course -> Section -> Lesson.

## Module: learning

### `POST /api/v1/learning/courses/{courseId}/enrolment`
**Purpose:** Enrol the caller in a published course, or re-activate an enrolment they previously left.
**Access:** authenticated + `@PreAuthorize("hasAuthority('enrolment:self')")` on `EnrolmentController.enrol`; service also refuses platform ADMIN (`currentUser.isAdmin`), course-team members and new enrolment in a PRIVATE category.
**Request**
- Path: `courseId` (UUID). No query params, no body.

**Success response:** `201 Created` (new enrolment) with `Location: /api/v1/learning/courses/{courseId}/enrolment`; `200 OK` (re-enrolment after leaving, no Location). Body `EnrolmentResponse`:

| Field | Type | Notes |
|---|---|---|
| id | UUID | enrolment id |
| courseId | UUID | |
| status | enum | `ACTIVE` or `COMPLETED` (a re-enrolment of a fully finished course returns `COMPLETED`) |
| progressPercent, completedLessons, totalLessons | int | percent = floor(completed*100/total), 0 if no lessons |
| enrolledAt | Instant | reset to now on re-enrolment |
| completedAt | Instant or null | |
| lastLessonId, lastAccessedAt | UUID/Instant or null | |

```json
{"id":"<uuid>","courseId":"<uuid>","status":"ACTIVE","progressPercent":0,"completedLessons":0,"totalLessons":12,"enrolledAt":"2026-12-12T08:00:00Z","completedAt":null,"lastLessonId":null,"lastAccessedAt":null}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 403 | `ACCESS_DENIED` | caller lacks authority `enrolment:self` |
| 403 | `ENROLMENT_FORBIDDEN` | caller is platform ADMIN ("Administrator accounts do not study courses") |
| 409 | `COURSE_TEAM_CANNOT_ENROL` | caller owns or assists this course |
| 409 | `COURSE_NOT_OPEN_FOR_ENROLMENT` | the course is in a PRIVATE category (also for a re-enrolment after leaving) |
| 404 | `COURSE_NOT_FOUND` | `CourseApi.findCourse` empty |
| 409 | `COURSE_NOT_PUBLISHED` | course exists but is not PUBLISHED (DRAFT or HIDDEN) |
| 409 | `ALREADY_ENROLLED` | existing enrolment is ACTIVE or COMPLETED, or a concurrent insert hit the unique key |
| 400 | `VALIDATION_ERROR` | `courseId` not a UUID |

**Logic**
1. `@PreAuthorize` check of `enrolment:self`.
2. `EnrolmentService.enrol` (class `@Transactional`): reject ADMIN -> `ENROLMENT_FORBIDDEN`.
3. `CourseApi.lockForEnrolment` (shared row lock, ordered against team and visibility changes), then load course; absent -> `COURSE_NOT_FOUND`; not published -> `COURSE_NOT_PUBLISHED`.
4. `CourseApi.isCourseTeamMember(courseId, userId)` true -> `COURSE_TEAM_CANNOT_ENROL`. Before creating or re-activating an enrolment, a PRIVATE category -> `COURSE_NOT_OPEN_FOR_ENROLMENT`.
5. Lookup `findByUserIdAndCourseId`. If present and status != DROPPED -> `ALREADY_ENROLLED`. If DROPPED: `reEnrol(now)` (status ACTIVE, `completedAt=null`, `enrolledAt=now`, old lesson progress kept), recompute progress from current lessons, `completeIfFinished` (may flip to COMPLETED), publish `LearningEvents.Enrolled(reEnrolment=true)` and, if completed now, `CourseCompleted`; return 200.
6. Otherwise `saveAndFlush(EnrolmentEntity.enrol(...))` (status ACTIVE); `DataIntegrityViolationException` -> `ALREADY_ENROLLED`; publish `Enrolled(reEnrolment=false)`; return 201 with progress 0 / total lessons.
7. Events are published through `ApplicationEventPublisher` inside the transaction. Unverified: the listeners and their delivery timing in other modules (not read).

**Backend techniques:** method security (`@EnableMethodSecurity`, `@PreAuthorize`) with permission authorities from the RBAC matrix (`role_permissions`); unique (user, course) enrolment row never deleted (leave = status DROPPED); Spring Modulith application events (`Enrolled`, `CourseCompleted`); race on the unique key mapped to a business error.

### `DELETE /api/v1/learning/courses/{courseId}/enrolment`
**Purpose:** Leave a course; lesson progress is kept.
**Access:** authenticated + `@PreAuthorize("hasAuthority('enrolment:self')")`; the enrolment is looked up by the caller's own user id (ownership by construction).
**Request**
- Path: `courseId` (UUID). No body.

**Success response:** `204 No Content`, empty body.
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 403 | `ACCESS_DENIED` | caller lacks `enrolment:self` |
| 404 | `ENROLMENT_NOT_FOUND` | no enrolment, or status already DROPPED |
| 409 | `ENROLMENT_COMPLETED` | enrolment is COMPLETED ("A completed course cannot be left") |
| 400 | `VALIDATION_ERROR` | bad UUID |

**Logic**
1. `@PreAuthorize`.
2. `EnrolmentService.leave` (`@Transactional`): find enrolment of (user, course) with `grantsAccess` (ACTIVE or COMPLETED) else `ENROLMENT_NOT_FOUND`.
3. If COMPLETED -> `ENROLMENT_COMPLETED`.
4. `e.leave()` sets status DROPPED (dirty checking flushes on commit); publish `LearningEvents.LeftCourse`.
5. Course publication state is not checked: leaving works for non-published courses.

**Backend techniques:** soft status change instead of delete (OQ-05, progress restored on re-enrol); `LeftCourse` event.

### `GET /api/v1/learning/courses/{courseId}/enrolment`
**Purpose:** Return the caller's own enrolment in a course (e.g. for the course-page button).
**Access:** authenticated; scoped to the caller's user id (no permission code).
**Request**
- Path: `courseId` (UUID). No query, no body.

**Success response:** `200 OK`, `EnrolmentResponse` (fields as in the enrol endpoint).
```json
{"id":"<uuid>","courseId":"<uuid>","status":"ACTIVE","progressPercent":25,"completedLessons":3,"totalLessons":12,"enrolledAt":"2026-12-01T08:00:00Z","completedAt":null,"lastLessonId":"<uuid>","lastAccessedAt":"2026-12-10T09:00:00Z"}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 404 | `ENROLMENT_NOT_FOUND` | never enrolled, or status DROPPED |
| 400 | `VALIDATION_ERROR` | bad UUID |

**Logic**
1. `EnrolmentService.get` (`readOnly` transaction): find (user, course), keep only `grantsAccess`.
2. Progress by `EnrolmentProgressCalculator`: completed lessons counted only among the course's current lessons (`CourseApi.findOrderedLessons`); total = current lesson count.
3. Does not check course publication state (works for hidden/draft courses) and never returns 403.

**Backend techniques:** none beyond a read-only transaction.

### `GET /api/v1/learning/my-courses`
**Purpose:** Page of the caller's courses for the "In progress" or "Completed" tab.
**Access:** authenticated; rows filtered by the caller's user id.
**Request**
- Query: `status` (enum `ACTIVE`|`COMPLETED`, default `ACTIVE`; `DROPPED` rejected), `page` (int, default 0), `size` (int, default 20, max 50 silently capped). No body.

**Success response:** `200 OK`, `PagedModel<MyCourseItem>`; order: `coalesce(lastAccessedAt, enrolledAt) desc, id`.

| Field | Type | Notes |
|---|---|---|
| enrolmentId, courseId | UUID | |
| courseTitle, thumbnailUrl, ownerName | string or null | null if `CourseApi.findCourses` lacks the course |
| status | enum | ACTIVE or COMPLETED |
| progressPercent | int | |
| lastLessonId, lastLessonTitle | UUID/string or null | title null if lesson removed |
| lastAccessedAt | Instant or null | |

```json
{"content":[{"enrolmentId":"<uuid>","courseId":"<uuid>","courseTitle":"Intro","thumbnailUrl":null,"ownerName":"Teacher","status":"ACTIVE","progressPercent":25,"lastLessonId":"<uuid>","lastLessonTitle":"Lesson 3","lastAccessedAt":"2026-12-10T09:00:00Z"}],"page":{"size":20,"number":0,"totalElements":1,"totalPages":1}}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | `status=DROPPED` (`errors.status`: "must be ACTIVE or COMPLETED") or an unknown enum value / non-numeric page or size |

**Logic**
1. `EnrolmentService.myCourses` (`readOnly`): null status -> ACTIVE; DROPPED -> `invalidStatusFilter`.
2. `EnrolmentRepository.findMyCourses(userId, status, pageable)`.
3. Batch lookups: `CourseApi.findCourses(ids)`, `findLessons(lastLessonIds)` (skipped when empty); progress for the whole page in one go (`EnrolmentProgressCalculator.of(list)`, one query for completed lessons).
4. Map each row to `MyCourseItem`. Courses are listed regardless of publication state (no filter in the code).

**Backend techniques:** batched cross-module lookups by id (no N+1, no cross-module JPA joins); Spring Data paging with explicit count query.

### `GET /api/v1/learning/courses/{courseId}/outline`
**Purpose:** Course outline (chapters and lessons) with the learner's state per lesson and course progress.
**Access:** authenticated + enrolment ACTIVE/COMPLETED and `learning:study` for STUDENT (`LearningContextLoader.loadForLearner`).
**Request**
- Path: `courseId` (UUID). No query, no body.

**Success response:** `200 OK`, `CourseOutlineResponse`.

| Field | Type | Notes |
|---|---|---|
| courseId, courseTitle | UUID, string | title null if course not found |
| progress | object | `{courseId, percent, completedLessons, totalLessons, status}` (status = enrolment status) |
| chapters[] | object | `chapterId, title, position, completedLessons, totalLessons, lessons[]` |
| lessons[] | object | `lessonId, title, type, position, durationSeconds (nullable), state` (`COMPLETED`/`IN_PROGRESS`/`NOT_STARTED`/`LOCKED`) |

```json
{"courseId":"<uuid>","courseTitle":"Intro","progress":{"courseId":"<uuid>","percent":50,"completedLessons":1,"totalLessons":2,"status":"ACTIVE"},"chapters":[{"chapterId":"<uuid>","title":"Ch 1","position":1,"completedLessons":1,"totalLessons":2,"lessons":[{"lessonId":"<uuid>","title":"L1","type":"VIDEO","position":1,"durationSeconds":600,"state":"COMPLETED"},{"lessonId":"<uuid>","title":"L2","type":"TEXT","position":2,"durationSeconds":null,"state":"NOT_STARTED"}]}]}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 403 | `NOT_ENROLLED` | no ACTIVE/COMPLETED enrolment |
| 403 | `STUDY_FORBIDDEN` | enrolled, but matrix no longer gives STUDENT `learning:study` |
| 400 | `VALIDATION_ERROR` | bad UUID |

**Logic**
1. `StudyService.outline` is `@Transactional` (read-write on purpose).
2. `loadForLearner` (see conventions); loads progress rows and ordered lessons into a `LessonSequence`.
3. Self-repair: `completeCourseIfFinished` - an ACTIVE enrolment with all lessons completed becomes COMPLETED and `CourseCompleted` is published (only write this endpoint can make).
4. Group lessons by chapter in order; state per lesson from `LessonSequence.stateOf`.
5. Non-published course: still served (no publication check on this path).

**Backend techniques:** `LessonSequence` (pure ordering/lock logic); idempotent course-completion repair; `CourseCompleted` event.

### `GET /api/v1/learning/courses/{courseId}/lessons/{lessonId}`
**Purpose:** Open one lesson: metadata, saved position, neighbours and the lesson material.
**Access:** authenticated + enrolment ACTIVE/COMPLETED + `learning:study` + course PUBLISHED (`loadForStudy`) + lesson open (sequential lock).
**Request**
- Path: `courseId`, `lessonId` (UUIDs). No query, no body.

**Success response:** `200 OK`, `LessonViewResponse`.

| Field | Type | Notes |
|---|---|---|
| courseId, lessonId, title, type | UUID/UUID/string/string | |
| durationSeconds | int or null | |
| state | enum | COMPLETED / IN_PROGRESS / NOT_STARTED (LOCKED cannot occur here) |
| positionSeconds, positionPercent | int or null | stored position |
| previousLessonId, nextLessonId | UUID or null | in course order |
| contentUrl, content | string or null | from `CourseApi.findLessonMaterial` |

```json
{"courseId":"<uuid>","lessonId":"<uuid>","title":"L1","type":"VIDEO","durationSeconds":600,"state":"IN_PROGRESS","positionSeconds":120,"positionPercent":null,"previousLessonId":null,"nextLessonId":"<uuid>","contentUrl":"https://example.test/v.mp4","content":null}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 403 | `NOT_ENROLLED` / `STUDY_FORBIDDEN` | as in outline |
| 403 | `COURSE_NOT_AVAILABLE` | enrolled but course missing or not PUBLISHED |
| 403 | `LESSON_LOCKED` | sequential unlock on and an earlier lesson incomplete; property `nextRequiredLessonId` |
| 404 | `LESSON_NOT_FOUND` | lesson not in the course (also if its material vanished between the two reads) |
| 400 | `VALIDATION_ERROR` | bad UUID |

**Logic**
1. `StudyService.openLesson`, `@Transactional(readOnly = true)`: no progress is written and `lastLessonId` is not updated by opening.
2. `loadForStudy`, then `requireOpen`.
3. Only after those pass, `CourseApi.findLessonMaterial(courseId, lessonId)` is read (material of locked/foreign lessons is never loaded); empty -> `LESSON_NOT_FOUND`.
4. Build response with `LessonSequence.previous/next`.

**Backend techniques:** check ordering to avoid leaking material; read-only transaction.

### `PUT /api/v1/learning/courses/{courseId}/lessons/{lessonId}/position`
**Purpose:** Save the learner's current position in a lesson (online, "latest wins"); auto-completes the lesson at the threshold.
**Access:** authenticated + enrolment ACTIVE/COMPLETED + `learning:study` + course PUBLISHED + lesson open (`loadForStudy`).
**Request**
- Path: `courseId`, `lessonId`. Body required (missing/unreadable body -> 400).

| Field | Type | Required | Validation |
|---|---|---|---|
| positionSeconds | integer | one of the two | `@PositiveOrZero`; clamped down to lesson `durationSeconds` if larger |
| positionPercent | integer | one of the two | `@Min(0) @Max(100)` |
| recordedAt | ISO-8601 Instant | no | null or later than server now -> server now is used |
```json
{"positionSeconds":312,"positionPercent":null,"recordedAt":"2026-12-12T10:20:00Z"}
```
**Success response:** `200 OK`, `LessonProgressResponse`: `lessonId`, `state` (`COMPLETED` or `IN_PROGRESS`), `positionSeconds`, `positionPercent`, `completedAt` (nullable), `applied` (false when the update was older than the stored one), `courseProgress` (`ProgressResponse`).
```json
{"lessonId":"<uuid>","state":"IN_PROGRESS","positionSeconds":312,"positionPercent":null,"completedAt":null,"applied":true,"courseProgress":{"courseId":"<uuid>","percent":0,"completedLessons":0,"totalLessons":12,"status":"ACTIVE"}}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | bean validation fails (`errors` map), body unreadable, or both position fields null (`errors.position`: "send positionSeconds or positionPercent") |
| 403 | `NOT_ENROLLED`, `STUDY_FORBIDDEN`, `COURSE_NOT_AVAILABLE`, `LESSON_LOCKED` | as in "open lesson" |
| 404 | `LESSON_NOT_FOUND` | lesson not in course |
| 409 | `CONCURRENT_UPDATE` | optimistic-lock or unique-key conflict (e.g. two first writes of the same lesson) escaping to the advice |

**Logic**
1. `@Valid` body binding (controller), then `StudyService.savePosition(..., PositionMode.LATEST)` in a read-write transaction.
2. Both positions null -> 400 (before any DB access).
3. `loadForStudy`, `requireOpen`.
4. `at = recordedAt` if not null and not after now, else now.
5. Clamp seconds to duration. Load or create `LessonProgressEntity`.
6. `applyLatest`: always grows `furthestSeconds/Percent` (max); updates position only if `at` is not before the stored `positionRecordedAt` (else `applied=false`).
7. Save progress; `enrolment.recordAccess(lessonId, at)` (updates `lastLessonId/lastAccessedAt` only if `at` is not older).
8. If not completed and the threshold is reached (`ProgressMath`: video furthestSeconds >= ceil(duration*threshold/100), or duration unknown/<=0; DOCUMENT/SLIDES furthestPercent >= threshold; TEXT never auto-completes), `completeInternal`: `markCompleted`, recompute sequence, `Enrolment.completeIfFinished`, publish `LessonCompleted` (and `CourseCompleted` if the course just finished). Threshold = `app.learning.completion-threshold-percent` (default 90).
9. Return state, stored position and fresh course progress.

**Backend techniques:** "latest wins" merge by `recordedAt` and a monotonic "furthest" column (`LessonProgressEntity`); future timestamps clamped to server time (BR-OFF-04); optimistic locking (`@Version` on enrolment and progress rows); Modulith events `LessonCompleted`/`CourseCompleted`.

### `POST /api/v1/learning/courses/{courseId}/lessons/{lessonId}/complete`
**Purpose:** Mark a lesson completed (idempotent); returns updated course progress and the next lesson.
**Access:** authenticated + enrolment + `learning:study` + course PUBLISHED + lesson open (`loadForStudy`).
**Request**
- Path: `courseId`, `lessonId`. Body optional (`@RequestBody(required=false)`); null body = no `recordedAt`.

| Field | Type | Required | Validation |
|---|---|---|---|
| recordedAt | ISO-8601 Instant | no | null or in the future -> server now |
```json
{"recordedAt":"2026-12-12T10:25:00Z"}
```
**Success response:** `200 OK`, `CompleteLessonResponse`: `lessonId`, `completedAt` (time stored when first completed), `courseProgress` (`ProgressResponse`), `nextLessonId` (null after the last lesson).
```json
{"lessonId":"<uuid>","completedAt":"2026-12-12T10:25:00Z","courseProgress":{"courseId":"<uuid>","percent":100,"completedLessons":12,"totalLessons":12,"status":"COMPLETED"},"nextLessonId":null}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | unreadable body / bad UUID or timestamp |
| 403 | `NOT_ENROLLED`, `STUDY_FORBIDDEN`, `COURSE_NOT_AVAILABLE`, `LESSON_LOCKED` | as above |
| 404 | `LESSON_NOT_FOUND` | lesson not in course |
| 422 | `COMPLETION_THRESHOLD_NOT_MET` | VIDEO lesson, not yet completed, furthest position below threshold; property `thresholdPercent` |
| 409 | `CONCURRENT_UPDATE` | write conflict |

**Logic**
1. `StudyService.complete` (read-write transaction): `loadForStudy`, `requireOpen`.
2. `at` = clamp(`recordedAt`, now).
3. Load/create progress row. If `lesson.isVideo()` and not completed and threshold not reached -> 422. Other types (document, slides, text) can be completed directly.
4. `enrolment.recordAccess`, then `completeInternal`: if already completed, no new event, but `completeCourseIfFinished` is re-run (repairs a course left ACTIVE by concurrent completions); else mark completed (first `completedAt` wins), save, recompute, `completeIfFinished`, publish `LessonCompleted` and possibly `CourseCompleted`.
5. Response uses the post-completion sequence; `nextLessonId` from it.

**Backend techniques:** idempotent completion (repeat calls change nothing and publish no second event); completion never reverted; Modulith events published inside the transaction.

### `GET /api/v1/learning/courses/{courseId}/resume`
**Purpose:** Tell the client which lesson (and position) "Continue" should open.
**Access:** authenticated + enrolment ACTIVE/COMPLETED + `learning:study` (`loadForLearner`; no publication check).
**Request**
- Path: `courseId`. No query, no body.

**Success response:** `200 OK`, `ResumeResponse`: `courseId`, `lessonId` (null if course has no lessons), `positionSeconds`, `positionPercent` (nullable), `reason` (`LAST_LESSON`, `NOT_STARTED`, `LAST_LESSON_REMOVED`, `COURSE_COMPLETED`).
```json
{"courseId":"<uuid>","lessonId":"<uuid>","positionSeconds":312,"positionPercent":null,"reason":"LAST_LESSON"}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 403 | `NOT_ENROLLED` / `STUDY_FORBIDDEN` | as in outline |
| 400 | `VALIDATION_ERROR` | bad UUID |

**Logic** (`StudyService.resume`, read-only)
1. Enrolment COMPLETED or all lessons completed -> first lesson, `COURSE_COMPLETED`.
2. Else if `lastLessonId` is set and still in the course -> that lesson, `LAST_LESSON`.
3. Else first incomplete lesson (or first lesson): reason `NOT_STARTED` if `lastLessonId` null, otherwise `LAST_LESSON_REMOVED`.
4. Position fields come from the progress row of the target lesson, null if none.

**Backend techniques:** none.

### `GET /api/v1/learning/courses/{courseId}/progress`
**Purpose:** Course progress for the caller.
**Access:** authenticated + enrolment ACTIVE/COMPLETED + `learning:study` (`loadForLearner`).
**Request**
- Path: `courseId`. No query, no body.

**Success response:** `200 OK`, `ProgressResponse`: `courseId`, `percent` (floor, 100 when completed >= total, 0 when no lessons), `completedLessons`, `totalLessons`, `status` (enrolment status).
```json
{"courseId":"<uuid>","percent":58,"completedLessons":7,"totalLessons":12,"status":"ACTIVE"}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 403 | `NOT_ENROLLED` / `STUDY_FORBIDDEN` | as in outline |
| 400 | `VALIDATION_ERROR` | bad UUID |

**Logic** (`StudyService.progress`, read-only): load context, count completed lessons among the course's current lessons, compute percent with `ProgressMath.percent`. Lessons removed from the course are ignored. Works for non-published courses. Does not repair status (unlike outline).

**Backend techniques:** none. (Also used internally by sync for the `progress` list.)

### `GET /api/v1/learning/courses/{courseId}/learners`
**Purpose:** Page of a course's learners with their progress, for the course team.
**Access:** authenticated + permission `course:learners:read` evaluated on the caller's course roles: `AccessPolicy.allows(CourseApi.courseRolesOf(courseId, caller), COURSE_LEARNERS_READ)` in `CourseLearnersService`. Course owner = COURSE_ADMIN (V8), teaching assistant = INSTRUCTOR (granted by V16). A platform ADMIN who is not on the team gets `NOT_COURSE_TEAM` (no admin bypass in the code).
**Request**
- Path: `courseId` (UUID).
- Query: `status` (enum `ACTIVE`|`COMPLETED`|`DROPPED`, optional, default all), `page` (default 0), `size` (default 20, max 50).

**Success response:** `200 OK`, `PagedModel<LearnerProgressItem>`, order `coalesce(lastAccessedAt, enrolledAt) desc, id`.

| Field | Type | Notes |
|---|---|---|
| userId | UUID | |
| learnerName | string or null | `AccountAdministration.findUser(..).displayName`; null if module bean or user missing |
| status | enum | ACTIVE / COMPLETED / DROPPED |
| progressPercent, completedLessons, totalLessons | int | |
| enrolledAt, lastAccessedAt, completedAt | Instant, nullable except enrolledAt | |
```json
{"content":[{"userId":"<uuid>","learnerName":"Learner A","status":"ACTIVE","progressPercent":38,"completedLessons":7,"totalLessons":18,"enrolledAt":"2026-12-01T03:00:00Z","lastAccessedAt":"2026-12-10T09:58:02Z","completedAt":null}],"page":{"size":20,"number":0,"totalElements":1,"totalPages":1}}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 404 | `COURSE_NOT_FOUND` | course id unknown (checked first) |
| 403 | `NOT_COURSE_TEAM` | caller's course roles lack `course:learners:read` |
| 400 | `VALIDATION_ERROR` | bad UUID, unknown `status` value |

**Logic** (`CourseLearnersService`, `readOnly` transaction)
1. `CourseApi.findCourse` else 404.
2. Permission check through the RBAC matrix (not a hard-coded membership test).
3. `findByCourse` or `findByCourseAndStatus` (two queries because PostgreSQL cannot type a null parameter).
4. Progress of the page in one batch; one `findUser` lookup per row (max 50).
5. No publication check: works for draft/hidden courses.

**Backend techniques:** permission-based authorization through `AccessPolicy` and `role_permissions` (V8 seed, V16 extra grant) so access can change by data migration; `ObjectProvider<AccountAdministration>` for an optional cross-module dependency.

### `POST /api/v1/learning/sync`
**Purpose:** Replay a queue of offline lesson operations (`SAVE_POSITION`, `COMPLETE_LESSON`) idempotently, with a per-operation result.
**Access:** authenticated; no `@PreAuthorize`. Each operation runs the normal study gate (enrolment, `learning:study`, course PUBLISHED) for the caller, so enrolment is enforced per operation, not per request. Receipts are keyed by the caller's user id, so one account never sees another's receipts.
**Request**
- No path or query params. Body `SyncRequest`: `{"operations":[...]}`.

| Field | Type | Required | Validation |
|---|---|---|---|
| operations | array | yes | `@NotNull`; elements `@NotNull @Valid`; more than 100 -> `400 SYNC_BATCH_TOO_LARGE` (checked in service, not by `@Size`); an empty array is accepted |
| operations[].operationId | UUID | yes | `@NotNull` - the only field that fails the whole request |
| operations[].type | string | per-op | must be `SAVE_POSITION` or `COMPLETE_LESSON` (read as text); else op REJECTED `VALIDATION_ERROR` |
| operations[].courseId, lessonId | UUID | per-op | required, else op REJECTED `VALIDATION_ERROR` |
| operations[].recordedAt | Instant | per-op | required |
| operations[].positionSeconds | int | SAVE_POSITION | >= 0 |
| operations[].positionPercent | int | SAVE_POSITION | 0..100; SAVE_POSITION needs at least one of the two |
```json
{"operations":[{"operationId":"<uuid>","type":"SAVE_POSITION","courseId":"<uuid>","lessonId":"<uuid>","positionSeconds":300,"positionPercent":null,"recordedAt":"2026-12-12T09:00:00Z"},{"operationId":"<uuid>","type":"COMPLETE_LESSON","courseId":"<uuid>","lessonId":"<uuid>","recordedAt":"2026-12-12T09:05:00Z"}]}
```
**Success response:** `200 OK` even if some operations are rejected. `SyncResponse`: `results[]` (same order as sent) and `progress[]` (one `ProgressResponse` per course touched by an APPLIED/IGNORED/conflict-resolved operation; courses where progress cannot be read are omitted).

| results[] field | Type | Notes |
|---|---|---|
| operationId | UUID | |
| status | enum | `APPLIED`, `DUPLICATE`, `IGNORED`, `REJECTED` |
| previousStatus | enum or null | only for DUPLICATE: stored first outcome (APPLIED, IGNORED, REJECTED) |
| code | string or null | reason when REJECTED; a DUPLICATE of a rejection repeats its code |
```json
{"results":[{"operationId":"<uuid>","status":"APPLIED","previousStatus":null,"code":null},{"operationId":"<uuid>","status":"DUPLICATE","previousStatus":"APPLIED","code":null}],"progress":[{"courseId":"<uuid>","percent":8,"completedLessons":1,"totalLessons":12,"status":"ACTIVE"}]}
```
(Null fields are shown as they serialize by default; no Jackson inclusion setting was found. Unverified at runtime.)

**Errors (whole request)**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | body unreadable, `operations` null, a null element, or an `operationId` missing/not a UUID |
| 400 | `SYNC_BATCH_TOO_LARGE` | more than 100 operations |

**Per-operation `code` when status is REJECTED**

| `code` | Cause | Stored as receipt? |
|---|---|---|
| `VALIDATION_ERROR` | invalid type/field (see table above) | no |
| `OPERATION_ID_REUSED` | same (user, operationId) already seen (stored receipt or earlier in this request) with a different payload digest | no (never overwrites receipt) |
| `NOT_ENROLLED`, `STUDY_FORBIDDEN`, `LESSON_NOT_FOUND`, `LESSON_LOCKED`, `COMPLETION_THRESHOLD_NOT_MET` | `ApiException` code from `StudyService` | yes |
| `COURSE_NOT_AVAILABLE` | course hidden/draft/missing | no (so a resend after restore is applied) |
| `CONCURRENT_UPDATE` | optimistic-lock failure, or constraint failure with no receipt found | no (device may retry) |
Any other `ApiException` code from the study path is stored the same way as the yes-rows.

**Logic**
1. Reject > 100 operations (`SYNC_BATCH_TOO_LARGE`).
2. Stable-sort indexes by `recordedAt` ascending, nulls last, then by position in the request (BR-OFF-04).
3. For each operation in that order: validate (`isValid`); invalid -> REJECTED `VALIDATION_ERROR`, nothing stored.
4. Compute `SyncPayloadDigest`: lowercase hex SHA-256 of `type|courseId|lessonId|recordedAt|positionSeconds|positionPercent` (position fields empty for COMPLETE_LESSON).
5. Same operationId already handled earlier in this request: different digest -> REJECTED `OPERATION_ID_REUSED`; same digest and recorded -> DUPLICATE with the first outcome; same digest but first outcome retryable (CONCURRENT_UPDATE/COURSE_NOT_AVAILABLE) -> processed again.
6. Else look up the receipt by (user_id, operation_id): present -> a stored digest that differs gives `OPERATION_ID_REUSED`; a null digest (legacy receipt) or equal digest gives DUPLICATE with `previousStatus` = stored result and its code. Nothing is applied again.
7. Else `SyncOperationExecutor.applyAndRecord` (`REQUIRES_NEW` transaction per operation): call `StudyService.savePosition(..., FURTHEST)` or `StudyService.complete`, then `saveAndFlush` the receipt (type, result, code, digest, processed_at) in the same transaction. SAVE_POSITION gives APPLIED if the position moved further, else IGNORED; COMPLETE_LESSON gives APPLIED (even if already completed).
8. On `ApiException`: the transaction rolled back (no progress written); `COURSE_NOT_AVAILABLE` is answered without a receipt; any other code is stored via `recordRejection` (own `REQUIRES_NEW` transaction) and answered REJECTED. `OptimisticLockingFailureException` -> REJECTED `CONCURRENT_UPDATE`, no receipt. `DataIntegrityViolationException` (receipt PK or progress unique key lost a race) -> re-read the winner's receipt and answer by step 6 (no receipt -> `CONCURRENT_UPDATE`).
9. After the loop, build `progress[]` by `StudyService.progress` per touched course; `ApiException` there skips the course.
10. `OfflineSyncService` is deliberately not `@Transactional`; one operation's failure never affects the others.

**Backend techniques:** idempotency receipts in `sync_operations` with composite PK (user_id, operation_id) (V11, previously operation_id alone in V4) and `payload_digest` CHAR(64) lowercase-hex check (V11; NULL = legacy); `SyncPayloadDigest` canonical SHA-256; per-item results APPLIED/DUPLICATE/IGNORED/REJECTED; `SyncOperationExecutor` as a separate bean so the Spring proxy opens `REQUIRES_NEW` (progress + receipt commit atomically); furthest-position rule (`PositionMode.FURTHEST`, `applyFurthest`) and never-reverted completion; retryable outcomes deliberately not stored; `SyncOperationCleanupService` (`@Scheduled`, conditional on `app.learning.sync-cleanup-enabled`, default true) deletes receipts with `processed_at` older than `app.learning.sync-retention-days` (default 90, must be >= 1, else startup fails) in batches of 1000, each in its own transaction (`TransactionTemplate`), every `app.learning.sync-cleanup-ms` (default 6 h, initial delay 10 min); index `idx_sync_operations_processed_at` (V20) serves that range scan, `idx_sync_operations_user (user_id, processed_at)` from V4.

## Module: offline

### `GET /api/v1/offline/practice-packages/{assessmentId}`
**Purpose:** Download a PRACTICE assessment (including correct answers and explanations) so a device can grade a practice attempt offline.
**Access:** authenticated (JWT; no `@PreAuthorize`). Active account (`UserApi.isActive`) checked in `OfflineGuardService`; enrolment (ACTIVE or COMPLETED, `LearningApi.isEnrolled`) enforced in `AssessmentApiAdapter.getPracticePackage`.
**Request**
- Path: `assessmentId` (UUID). No query, no body.

**Success response:** `200 OK`, `PracticePackageView`.

| Field | Type | Notes |
|---|---|---|
| id, courseId, lessonId | UUID | lessonId may be null (Unverified: nullability not checked in entity) |
| title, description | string | |
| mode | string | always `PRACTICE` here |
| status | string | always `PUBLISHED` here |
| timeLimitMinutes, maxAttempts | int or null | |
| totalPoints | decimal | |
| version | long | |
| createdAt, updatedAt | Instant | |
| questions[] | object | `id, questionOrder, questionType, content, optionsJson (string), correctAnswer, explanation, points`, ordered by `questionOrder` |
```json
{"id":"<uuid>","courseId":"<uuid>","lessonId":null,"title":"Quiz 1","description":"","mode":"PRACTICE","status":"PUBLISHED","timeLimitMinutes":null,"maxAttempts":null,"totalPoints":10,"version":1,"createdAt":"2026-12-01T08:00:00Z","updatedAt":"2026-12-01T08:00:00Z","questions":[{"id":"<uuid>","questionOrder":1,"questionType":"MULTIPLE_CHOICE","content":"Q?","optionsJson":"[\"A\",\"B\"]","correctAnswer":"A","explanation":"Why","points":10}]}
```


**Errors**

| HTTP | `code` | When |
|---|---|---|
| 403 | `ACCOUNT_LOCKED` | `UserApi.isActive(userId)` false (offline-module check, detail "Inactive or locked accounts cannot sync offline data") |
| 404 | `ASSESSMENT_NOT_FOUND` | assessment id unknown |
| 403 | `NOT_ENROLLED` | caller has no ACTIVE/COMPLETED enrolment in the assessment's course |
| 403 | `COURSE_NOT_AVAILABLE` | the course is not PUBLISHED (DRAFT or HIDDEN) |
| 400 | `ASSESSMENT_NOT_PUBLISHED` | assessment status is not PUBLISHED |
| 403 | `OFFLINE_GRADED_DOWNLOAD_FORBIDDEN` | assessment mode is not PRACTICE (GRADED) |
| 400 | `VALIDATION_ERROR` | `assessmentId` not a UUID |

**Logic**
1. `OfflineGuardService.getPracticePackage`: `verifyActiveUser` (403 `ACCOUNT_LOCKED`).
2. Delegate to `AssessmentApi.getPracticePackage` (`@Transactional(readOnly=true)`), checks in this order: assessment exists, enrolled, course available, assessment PUBLISHED, mode PRACTICE.
3. Load questions ordered by `questionOrder` and map to `PracticePackageView`.
4. The package deliberately contains `correctAnswer` and `explanation` (documented product decision in `OfflineSyncController`); GRADED assessments are never packaged.

**Backend techniques:** module boundary via public `AssessmentApi`/`LearningApi`/`UserApi` (IDs only); authorization of data by enrolment in the owning module rather than in the offline module.

### `POST /api/v1/offline/sync`
**Purpose:** Upload PRACTICE attempts completed offline; each item is recorded once and answered APPLIED, DUPLICATE or REJECTED.
**Access:** authenticated (JWT; no `@PreAuthorize`); active account checked first; per item, enrolment and assessment state are checked in `AssessmentApiAdapter.recordOfflinePractice` (the item is REJECTED, not the request).
**Request**
- No path/query params. Body `OfflineSyncRequest`:

| Field | Type | Required | Validation |
|---|---|---|---|
| items | array | yes | `@NotEmpty`, `@Size(max=100)` ("Maximum 100 offline items per sync request"), elements `@NotNull @Valid` |
| items[].localAttemptId | UUID | declared nullable in DTO, but effectively required | null -> item REJECTED `LOCAL_ATTEMPT_ID_REQUIRED` |
| items[].assessmentId | UUID | yes | `@NotNull` |
| items[].score | decimal | no | checked per item: 0..assessment `totalPoints`; value is validated but not stored |
| items[].startedAt | Instant | yes | `@NotNull` |
| items[].completedAt | Instant | yes | `@NotNull` |
```json
{"items":[{"localAttemptId":"<uuid>","assessmentId":"<uuid>","score":8.5,"startedAt":"2026-12-12T09:00:00Z","completedAt":"2026-12-12T09:10:00Z"}]}
```
**Success response:** `200 OK`, `OfflineSyncResponse` (also when every item is rejected).

| Field | Type | Notes |
|---|---|---|
| syncedCount | int | number of APPLIED items |
| syncedAttemptIds | UUID[] | attempt ids of APPLIED items only |
| results[] | object | per item in request order: `localAttemptId`, `assessmentId`, `status` (`APPLIED`/`DUPLICATE`/`REJECTED`), `attemptId` (null if REJECTED), `code`, `detail` (both null unless REJECTED) |
```json
{"syncedCount":1,"syncedAttemptIds":["<uuid>"],"results":[{"localAttemptId":"<uuid>","assessmentId":"<uuid>","status":"APPLIED","attemptId":"<uuid>","code":null,"detail":null},{"localAttemptId":"<uuid>","assessmentId":"<uuid>","status":"REJECTED","attemptId":null,"code":"INVALID_SCORE","detail":"Score must be between 0 and 10"}]}
```
**Errors**

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | body unreadable; `items` null/empty/over 100; an item missing `assessmentId`, `startedAt` or `completedAt` (`errors` map) |
| 403 | `ACCOUNT_LOCKED` | account not active (`UserApi.isActive`) |
| 409 | `CONCURRENT_UPDATE` | an integrity violation that also fails on the retry; a race between two copies of one item is retried and answered DUPLICATE |

**Per-item rejection codes** (status REJECTED, in check order)

| `code` | When |
|---|---|
| `LOCAL_ATTEMPT_ID_REQUIRED` | `localAttemptId` null |
| (DUPLICATE, not a rejection) | an attempt with the same (student, localAttemptId) exists; returns its `attemptId`; checked before the other rules |
| `ASSESSMENT_NOT_FOUND` | unknown `assessmentId` |
| `OFFLINE_GRADED_SUBMISSION_FORBIDDEN` | assessment mode GRADED |
| `NOT_ENROLLED` | no ACTIVE/COMPLETED enrolment in the course |
| `COURSE_NOT_AVAILABLE` | the course is not PUBLISHED; nothing is stored, so the device may resend later |
| `ASSESSMENT_NOT_PUBLISHED` | status not PUBLISHED |
| `INVALID_TIMESTAMPS` | `completedAt` before `startedAt` |
| `TIMESTAMP_IN_FUTURE` | `startedAt` or `completedAt` later than server now + 5 minutes |
| `INVALID_SCORE` | `score` < 0 or > `totalPoints` |

**Logic**
1. `@Valid` binding; `OfflineGuardService.syncOfflineAttempts` (not transactional itself): `verifyActiveUser`.
2. For each item in request order (no sorting) call `AssessmentApi.recordOfflinePractice`, a separate `@Transactional` unit per item, so a rejected item does not affect the others.
3. Inside: local-id required, duplicate lookup by (studentId, localAttemptId), then the checks in the table above.
4. On success insert `AssessmentAttemptEntity`: status `GRADED`, `offlineSync=true`, `localAttemptId` set, `score=null` (client score is never stored as an official grade), `startedAt` as reported by the device, `submittedAt=completedAt`.
5. Map outcome: rejection code -> REJECTED; duplicate -> DUPLICATE (with existing attempt id); else APPLIED and the id is added to `syncedAttemptIds`.
6. Return counts and per-item results. No receipt table is used here; idempotency is the attempt row itself.

**Backend techniques:** offline practice receipts by `local_attempt_id` (V13: nullable column plus partial unique index on (student_id, local_attempt_id) where not null); per-item results APPLIED/DUPLICATE/REJECTED (no IGNORED here); per-item transactions in the Assessment module adapter; client clock-skew allowance of 5 minutes (`MAX_CLIENT_CLOCK_AHEAD`); score deliberately untrusted (D9 note in code). Not using the `sync_operations` receipts, digest or cleanup scheduler.

## Module: assessment

Base path `/api/v1` (both controllers: `@RequestMapping("/api/v1")`). All 17 routes need a valid bearer JWT: they are not in the public lists of `SecurityConfig`, so `anyRequest().authenticated()` applies (missing/invalid token: 401, empty body, from Spring Security). The caller id is `jwt.getSubject()`. Course-level permission is decided in services, not by `@PreAuthorize`.

Errors use Problem Details (`shared.error.ApiExceptionHandler`): `type=about:blank`, `title`, `status`, `detail`, `instance`, `code`. Common errors for every endpoint with a body or typed params:

| HTTP | `code` | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Bean Validation failure (adds an `errors` map field -> message), malformed JSON, bad UUID/enum in path or query |
| 409 | `CONCURRENT_UPDATE` | `OptimisticLockingFailureException` (`@Version` on `assessments` and `assessment_attempts`) or `DataIntegrityViolationException` (e.g. unique index `uq_assessment_questions_order`) |

Permission model (`AccessPolicy` + `V8` role matrix). Roles in a course come from `CourseApi.courseRolesOf`: course creator = `COURSE_ADMIN`; team member = `INSTRUCTOR` (with per-assistant `can_grade` flag); `STUDENT` is added only when `LearningApi.isEnrolled` is true (taking actions only). Grants in `role_permissions`: `COURSE_ADMIN` has `assessment:create`, `assessment:update`, `assessment:publish`, `assessment:grade`; `STUDENT` has `assessment:take`; `INSTRUCTOR` has no assessment row, but `AccessPolicy.allows(CourseRoles, ..)` returns true for `assessment:grade` when `canGrade` is true (flag is dropped unless the role is INSTRUCTOR). So an INSTRUCTOR with `can_grade` can list/grade attempts but cannot create, edit, publish or take assessments; the course creator cannot take assessments (no `assessment:take`) unless also enrolled as STUDENT. Every permission failure is `403 ASSESSMENT_FORBIDDEN`.

### Authoring

### `GET /api/v1/courses/{courseId}/assessments`
**Purpose:** List the assessments of a course, newest first.
**Access:** `assessment:update` or `assessment:grade` (course team) sees DRAFT and PUBLISHED; otherwise needs `assessment:take` (enrolled STUDENT) and sees PUBLISHED only. Enforced in `AssessmentAuthoringService.listAssessments` via `AccessPolicy`.
**Request**
- Path: `courseId` UUID.
- Query: `lessonId` UUID (optional, filter); `page` int, default 0 (negative treated as 0); `size` int, default 20, clamped to 1..50.
- No body.

**Success response:** 200, `PageResponse<AssessmentSummaryResponse>`; no questions, so no answers are exposed. Sort `createdAt` DESC.

| field | type | note |
|---|---|---|
| `content[]` | array | each: `id`, `courseId`, `lessonId` (nullable), `title`, `description`, `mode` (PRACTICE/GRADED), `status` (DRAFT/PUBLISHED), `timeLimitMinutes`, `maxAttempts` (nullable ints), `totalPoints` (decimal), `createdAt` (ISO-8601) |
| `page` | object | `size`, `number`, `totalElements`, `totalPages` |

```json
{"content":[{"id":"<uuid>","courseId":"<uuid>","lessonId":null,"title":"Quiz 1","description":null,"mode":"GRADED","status":"PUBLISHED","timeLimitMinutes":30,"maxAttempts":1,"totalPoints":10.00,"createdAt":"2026-01-01T00:00:00Z"}],"page":{"size":20,"number":0,"totalElements":1,"totalPages":1}}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 404 | `COURSE_NOT_FOUND` | course does not exist |
| 403 | `ASSESSMENT_FORBIDDEN` | neither team grant nor enrolled-student `assessment:take` |
| 400 | `VALIDATION_ERROR` | non-UUID id / non-numeric page |

**Logic:**
1. `courseApi.findCourse` -> 404 if absent.
2. Load `CourseRoles`; `canSeeDrafts` = allows `assessment:update` OR `assessment:grade`.
3. If not `canSeeDrafts`: add STUDENT if enrolled; require `assessment:take`, else 403.
4. Build `PageRequest` (page >= 0, size 1..50, `createdAt` DESC).
5. Query by course (+ lesson) and, for non-team callers, `status = PUBLISHED`; map to summaries.

**Backend techniques:** read-only transaction; page size clamp (no error for out-of-range values).

### `POST /api/v1/courses/{courseId}/assessments`
**Purpose:** Create an empty DRAFT assessment in a course.
**Access:** `assessment:create` (course creator `COURSE_ADMIN`); checked in `AssessmentAuthoringService.requirePermission` after the course-existence check.
**Request**
- Path: `courseId` UUID.
- Body `CreateAssessmentRequest`:

| field | type | required | validation/limits |
|---|---|---|---|
| `lessonId` | UUID | no | must be a lesson of this course (service check) |
| `title` | string | yes | `@NotBlank`, max 200 |
| `description` | string | no | none (column TEXT) |
| `mode` | enum PRACTICE/GRADED | yes | `@NotNull` |
| `timeLimitMinutes` | int | no | `@Positive` |
| `maxAttempts` | int | no | `@Positive`; if absent: 1 for GRADED, null (unlimited) for PRACTICE |

```json
{"lessonId":null,"title":"Quiz 1","description":"Chapter 1","mode":"GRADED","timeLimitMinutes":30,"maxAttempts":null}
```
**Success response:** 201, `AssessmentResponse` with `questions: []`.

| field | type |
|---|---|
| `id`, `courseId`, `lessonId` | UUID (lessonId nullable) |
| `title`, `description` | string |
| `mode`, `status` | enum; new status is `DRAFT` (entity default) |
| `timeLimitMinutes`, `maxAttempts` | int or null |
| `totalPoints` | decimal, 0 |
| `createdAt` | ISO-8601 |
| `questions` | array of `QuestionDto` (`id`, `questionOrder`, `questionType`, `content`, `optionsJson`, `correctAnswer`, `explanation`, `points`); empty here |

```json
{"id":"<uuid>","courseId":"<uuid>","lessonId":null,"title":"Quiz 1","description":"Chapter 1","mode":"GRADED","status":"DRAFT","timeLimitMinutes":30,"maxAttempts":1,"totalPoints":0,"createdAt":"2026-01-01T00:00:00Z","questions":[]}
```
Answers hidden: none (no questions yet).
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | body constraints |
| 400 | `INVALID_LESSON` | `lessonId` unknown or belongs to another course |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:create` |
| 404 | `COURSE_NOT_FOUND` | course missing |

**Logic:**
1. Bean Validation of body.
2. `findCourse` -> 404.
3. Permission `assessment:create` -> 403.
4. If `lessonId`: `courseApi.findLessons` must return a lesson with the same `courseId`, else 400 `INVALID_LESSON`.
5. Build entity (`createdBy` = caller; `maxAttempts` default rule), save, return with empty question list.

**Backend techniques:** single `@Transactional`. Cross-module data (course, lesson) only through `CourseApi` by ID; no cross-module FK.

### `POST /api/v1/assessments/{assessmentId}/questions`
**Purpose:** Add one question to a DRAFT assessment and recompute its total points.
**Access:** `assessment:update` (course creator); `AssessmentAuthoringService.requirePermission` before the row lock.
**Request**
- Path: `assessmentId` UUID.
- Body `CreateQuestionRequest`:

| field | type | required | validation/limits |
|---|---|---|---|
| `questionOrder` | int | yes (absent binds to 0 and fails) | `@Positive`; unique per assessment |
| `questionType` | enum MULTIPLE_CHOICE/ESSAY | yes | `@NotNull` |
| `content` | string | yes | `@NotBlank` |
| `optionsJson` | string (JSON array of strings) | MC: yes; ESSAY: must be blank/absent | MC: >= 2 options, distinct ignoring case/trim |
| `correctAnswer` | string | MC: yes; ESSAY: must be blank/absent | MC: must equal an option (trim, case-insensitive) |
| `explanation` | string | no | none |
| `points` | decimal | yes | `@DecimalMin("0.01")`, `@Digits(4,2)` |

```json
{"questionOrder":1,"questionType":"MULTIPLE_CHOICE","content":"2+2?","optionsJson":"[\"3\",\"4\"]","correctAnswer":"4","explanation":"Basic","points":1.00}
```
**Success response:** 201, `AssessmentResponse` (same fields as create) with all questions ordered by `questionOrder` ASC and updated `totalPoints`. Questions are returned with `correctAnswer` and `explanation` (author view, `QuestionDto.withAnswer`).
```json
{"id":"<uuid>","courseId":"<uuid>","lessonId":null,"title":"Quiz 1","description":null,"mode":"GRADED","status":"DRAFT","timeLimitMinutes":30,"maxAttempts":1,"totalPoints":1.00,"createdAt":"2026-01-01T00:00:00Z","questions":[{"id":"<uuid>","questionOrder":1,"questionType":"MULTIPLE_CHOICE","content":"2+2?","optionsJson":"[\"3\",\"4\"]","correctAnswer":"4","explanation":"Basic","points":1.00}]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | body constraints |
| 400 | `INVALID_QUESTION_OPTIONS` | MC without options, bad JSON, < 2 options, a null or blank option, duplicate options; ESSAY with options |
| 400 | `TOO_MANY_QUESTIONS` | the assessment already has 500 questions |
| 400 | `INVALID_CORRECT_ANSWER` | MC without key or key not in options; ESSAY with key |
| 400 | `TOTAL_POINTS_TOO_LARGE` | sum of points > 9999.99 |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:update` |
| 404 | `ASSESSMENT_NOT_FOUND` | unknown id |
| 409 | `ASSESSMENT_LOCKED` | status is PUBLISHED |
| 409 | `DUPLICATE_QUESTION_ORDER` | order already used |

**Logic:**
1. Validate body.
2. Read the assessment's course id without a lock -> 404; permission `assessment:update` -> 403.
3. `findByIdForUpdate` (row lock) -> 404.
4. Status must be DRAFT -> else 409 `ASSESSMENT_LOCKED`.
5. `QuestionValidator.validate(type, options, key)`.
6. Duplicate `questionOrder` check -> 409.
7. Total-points overflow check (NUMERIC(6,2)) -> 400.
8. Save question; reload all, set `totalPoints` = sum, save assessment; return.

**Backend techniques:** pessimistic `FOR UPDATE` on the assessment row (`AssessmentRepository.findByIdForUpdate`) serialises edits/publish/start; unique index `uq_assessment_questions_order` (V12) as backstop; validator shared with edit (`QuestionValidator`).

### `POST /api/v1/assessments/{assessmentId}/publish`
**Purpose:** Move a DRAFT assessment with at least one question to PUBLISHED (idempotent).
**Access:** `assessment:publish` (course creator); `requirePermission`.
**Request**
- Path: `assessmentId` UUID. No body.

**Success response:** 200, `AssessmentResponse` with questions including `correctAnswer`/`explanation` (author view). If already PUBLISHED, returns the same view with 200 and no change.
```json
{"id":"<uuid>","courseId":"<uuid>","lessonId":null,"title":"Quiz 1","description":null,"mode":"GRADED","status":"PUBLISHED","timeLimitMinutes":30,"maxAttempts":1,"totalPoints":1.00,"createdAt":"2026-01-01T00:00:00Z","questions":[{"id":"<uuid>","questionOrder":1,"questionType":"ESSAY","content":"Explain","optionsJson":null,"correctAnswer":null,"explanation":null,"points":1.00}]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 404 | `ASSESSMENT_NOT_FOUND` | unknown id |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:publish` |
| 400 | `EMPTY_ASSESSMENT` | DRAFT without questions |

**Logic:**
1. Read the course id -> 404; permission `assessment:publish` -> 403 (before any lock or status handling, so non-authors never learn the state).
2. `findByIdForUpdate` -> 404.
3. Load questions.
4. If already PUBLISHED: return view.
5. If no questions: 400.
6. Set PUBLISHED, save, return.

**Backend techniques:** assessment row `FOR UPDATE`; `@Version` on `AssessmentEntity`. There is no un-publish endpoint.

### `GET /api/v1/assessments/{assessmentId}/authoring`
**Purpose:** Return the author's view of an assessment, with every key and explanation, in any status.
**Access:** `assessment:update`; `AssessmentAccess.requireCourse` in `AssessmentDraftEditingService.authoringView`.
**Request**
- Path: `assessmentId` UUID. No body.

**Success response:** 200, `AssessmentResponse` (same shape as above), questions sorted by `questionOrder`, always with `correctAnswer` and `explanation`.
```json
{"id":"<uuid>","courseId":"<uuid>","lessonId":null,"title":"Quiz 1","description":null,"mode":"PRACTICE","status":"DRAFT","timeLimitMinutes":null,"maxAttempts":null,"totalPoints":0,"createdAt":"2026-01-01T00:00:00Z","questions":[]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 404 | `ASSESSMENT_NOT_FOUND` | unknown id |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:update` (learners, `can_grade`-only assistants) |

**Logic:**
1. `findById` (no lock) -> 404.
2. `requireCourse(..., ASSESSMENT_UPDATE)` -> 403.
3. Load questions ordered, map with answers.

**Backend techniques:** read-only transaction, no lock.

### `PATCH /api/v1/assessments/{assessmentId}`
**Purpose:** Partially edit title, description, time limit or max attempts of a DRAFT assessment.
**Access:** `assessment:update`; `AssessmentAccess.requireCourse` inside `lockDraft`.
**Request**
- Path: `assessmentId` UUID.
- Body `UpdateAssessmentRequest` (absent/null field keeps its value; `mode` and course cannot change):

| field | type | required | validation/limits |
|---|---|---|---|
| `title` | string | no | max 200, `@Pattern .*\S.*` (not blank) |
| `description` | string | no | blank string clears it to null |
| `timeLimitMinutes` | int | no | `@Positive` |
| `maxAttempts` | int | no | `@Positive` |
| `clearTimeLimitMinutes` | boolean | no | `true` removes the time limit (null = no limit). Contradicts a `timeLimitMinutes` value in the same body |
| `clearMaxAttempts` | boolean | no | `true` removes the attempt limit (null = unlimited). PRACTICE only. Contradicts a `maxAttempts` value in the same body |

A flag that is `false` or absent changes nothing, so existing clients behave as before. JSON cannot tell an absent field from `null` after binding, which is why the reset is an explicit flag and not a `null` value.

```json
{"title":"Quiz 1 (v2)","timeLimitMinutes":45}
{"clearTimeLimitMinutes":true,"clearMaxAttempts":true}
```
**Success response:** 200, `AssessmentResponse` with all questions and keys (author view).
```json
{"id":"<uuid>","courseId":"<uuid>","lessonId":null,"title":"Quiz 1 (v2)","description":null,"mode":"GRADED","status":"DRAFT","timeLimitMinutes":45,"maxAttempts":1,"totalPoints":1.00,"createdAt":"2026-01-01T00:00:00Z","questions":[]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | body constraints |
| 400 | `CONFLICTING_FIELDS` | a value and its clear flag in the same body (`timeLimitMinutes` with `clearTimeLimitMinutes`, `maxAttempts` with `clearMaxAttempts`) |
| 400 | `UNLIMITED_ATTEMPTS_NOT_ALLOWED` | `clearMaxAttempts` on a GRADED assessment (it always has a finite attempt limit; creation defaults it to 1) |
| 404 | `ASSESSMENT_NOT_FOUND` | unknown id |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:update` |
| 409 | `ASSESSMENT_LOCKED` | status PUBLISHED |

**Logic:**
1. Validate body.
2. `lockDraft`: course id -> 404; permission -> 403; `findByIdForUpdate` -> 404; status DRAFT else 409.
3. Contradictory value plus flag -> 400; `clearMaxAttempts` on GRADED -> 400 (checked before any field changes).
4. Apply: a clear flag sets the field to null, otherwise a non-null value replaces it, otherwise the field is kept; save; return author view.

**Backend techniques:** assessment row `FOR UPDATE` so an edit cannot interleave with publish or start.

### `PATCH /api/v1/assessments/{assessmentId}/questions/{questionId}`
**Purpose:** Partially edit a question of a DRAFT assessment, keeping the creation rules.
**Access:** `assessment:update`; `lockDraft` -> `AssessmentAccess.requireCourse`.
**Request**
- Path: `assessmentId`, `questionId` UUID.
- Body `UpdateQuestionRequest` (null keeps the value; for `optionsJson`, `correctAnswer`, `explanation` a blank string clears it, which turns MC into ESSAY when combined with `questionType`):

| field | type | required | validation/limits |
|---|---|---|---|
| `questionOrder` | int | no | `@Positive`; must be unique among other questions |
| `questionType` | enum | no | MULTIPLE_CHOICE/ESSAY |
| `content` | string | no | `@Pattern .*\S.*` with DOTALL (not blank; line breaks allowed) |
| `optionsJson` | string | no | merged result checked by `QuestionValidator` |
| `correctAnswer` | string | no | merged result checked by `QuestionValidator` |
| `explanation` | string | no | blank clears |
| `points` | decimal | no | `>= 0.01`, `@Digits(4,2)` |

```json
{"questionType":"ESSAY","optionsJson":"","correctAnswer":"","points":2.00}
```
**Success response:** 200, `AssessmentResponse` (author view with keys), questions sorted by `questionOrder`, `totalPoints` recomputed.
```json
{"id":"<uuid>","courseId":"<uuid>","lessonId":null,"title":"Quiz 1","description":null,"mode":"GRADED","status":"DRAFT","timeLimitMinutes":30,"maxAttempts":1,"totalPoints":2.00,"createdAt":"2026-01-01T00:00:00Z","questions":[{"id":"<uuid>","questionOrder":1,"questionType":"ESSAY","content":"2+2?","optionsJson":null,"correctAnswer":null,"explanation":"Basic","points":2.00}]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | body constraints |
| 400 | `INVALID_QUESTION_OPTIONS` / `INVALID_CORRECT_ANSWER` | merged question violates rules (same as add) |
| 400 | `TOTAL_POINTS_TOO_LARGE` | new total > 9999.99 |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:update` |
| 404 | `ASSESSMENT_NOT_FOUND` / `QUESTION_NOT_FOUND` | unknown assessment / question not in this assessment |
| 409 | `ASSESSMENT_LOCKED` | PUBLISHED |
| 409 | `DUPLICATE_QUESTION_ORDER` | order used by another question |

**Logic:**
1. Validate body.
2. `lockDraft` (lock, permission, DRAFT).
3. Load all questions; find target -> 404 `QUESTION_NOT_FOUND`.
4. Merge fields (blank -> null for options/key), `QuestionValidator.validate`.
5. Order uniqueness vs other questions -> 409.
6. Total-points overflow -> 400.
7. Apply changes, save question and assessment `totalPoints`, return view.

**Backend techniques:** assessment row `FOR UPDATE`; validator shared with create so an edit cannot produce what creation refuses.

### `DELETE /api/v1/assessments/{assessmentId}/questions/{questionId}`
**Purpose:** Delete a question of a DRAFT assessment.
**Access:** `assessment:update`; `lockDraft`.
**Request**
- Path: `assessmentId`, `questionId` UUID. No body.

**Success response:** 204, no body. Remaining questions keep their `questionOrder` (gaps allowed); `totalPoints` is recomputed.
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:update` |
| 404 | `ASSESSMENT_NOT_FOUND` / `QUESTION_NOT_FOUND` | unknown ids |
| 409 | `ASSESSMENT_LOCKED` | PUBLISHED |

**Logic:**
1. `lockDraft`.
2. Find question in the assessment -> 404.
3. Delete it; set `totalPoints` to sum of the rest; save assessment.

**Backend techniques:** assessment row `FOR UPDATE` so two concurrent edits cannot recompute `total_points` from stale lists.

## Execution and grading

Attempt state machine (`AttemptStatus`): `IN_PROGRESS` -> `SUBMITTED` (has an ESSAY question, not all graded) or `GRADED` (no essay, or all answers graded). `SUBMITTED` -> `GRADED` when the last essay is graded; grading can be repeated. Assessment: `DRAFT` -> `PUBLISHED`. There is no separate publication of grades (removed by owner decision 21/12/2026, migration V23): once an attempt is `SUBMITTED` or `GRADED` its student sees the score at once. Lock order used everywhere: assessment row first, attempt row second.

### `POST /api/v1/assessments/{assessmentId}/attempts`
**Purpose:** Start an attempt, or resume the learner's open one.
**Access:** `assessment:take` (enrolled STUDENT); `requireStudentPermission` in `AssessmentExecutionService.startAttempt`, before any lock.
**Request**
- Path: `assessmentId` UUID. No body.

**Success response:** 201 when a new attempt row was created, 200 when the existing IN_PROGRESS attempt (not expired, grace period included) is returned. Body `AttemptResponse`:

| field | type | note |
|---|---|---|
| `attemptId`, `assessmentId` | UUID | |
| `status` | enum | IN_PROGRESS |
| `startedAt`, `deadlineAt`, `submittedAt` | ISO-8601 | `deadlineAt` null when no time limit; `submittedAt` null |
| `score` | decimal/null | null |
| `questions[]` | `QuestionDto` | PRACTICE: `correctAnswer`+`explanation` included; GRADED: both null |

```json
{"attemptId":"<uuid>","assessmentId":"<uuid>","status":"IN_PROGRESS","startedAt":"2026-01-01T00:00:00Z","deadlineAt":"2026-01-01T00:30:00Z","submittedAt":null,"score":null,"questions":[{"id":"<uuid>","questionOrder":1,"questionType":"MULTIPLE_CHOICE","content":"2+2?","optionsJson":"[\"3\",\"4\"]","correctAnswer":null,"explanation":null,"points":1.00}]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 404 | `ASSESSMENT_NOT_FOUND` | unknown id |
| 400 | `ASSESSMENT_NOT_PUBLISHED` | status DRAFT |
| 403 | `ASSESSMENT_FORBIDDEN` | not enrolled / lacks `assessment:take` |
| 403 | `COURSE_NOT_AVAILABLE` | a new attempt while the course is not PUBLISHED (an open attempt can still be resumed and finished) |
| 403 | `MAX_ATTEMPTS_EXCEEDED` | non-offline attempts >= `maxAttempts` |

**Logic:**
1. Read the course id -> 404; permission `assessment:take` -> 403.
2. `findByIdForUpdate` on the assessment -> 404.
3. Status must be PUBLISHED -> 400.
4. `now` from injected `Clock`. Find latest IN_PROGRESS attempt of this student; if it is not expired (deadline plus grace): return it with 200. Otherwise a new attempt needs an available course -> 403 `COURSE_NOT_AVAILABLE`.
5. If `maxAttempts` set: count attempts with `is_offline_sync = false` (includes the expired open one); >= max -> 403.
6. Create IN_PROGRESS attempt, `deadlineAt = now + timeLimitMinutes` if limited; return 201.

**Backend techniques:** assessment row `FOR UPDATE` prevents two parallel starts exceeding `maxAttempts` or creating two open attempts; deadline from server clock. An expired open attempt is not resumed and still counts toward the limit until the expiry job or a submit closes it.

### `GET /api/v1/attempts/{attemptId}`
**Purpose:** Reload an attempt with the learner's saved answers so it can be resumed.
**Access:** attempt owner (`FORBIDDEN_ATTEMPT` otherwise) and `assessment:take` (`requireStudentPermission`).
**Request**
- Path: `attemptId` UUID. No body.

**Success response:** 200, `AttemptDetailResponse`; never contains correct answers or explanations.

| field | type | note |
|---|---|---|
| `attemptId`, `assessmentId` | UUID | |
| `assessmentTitle`, `courseId` | string, UUID | |
| `status` | enum | |
| `startedAt`, `deadlineAt`, `submittedAt` | ISO-8601/null | |
| `draftRevision` | int | revision to echo in the next autosave (0 for new attempt) |
| `questions[]` | array | `id`, `questionOrder`, `questionType`, `content`, `optionsJson`, `points`, `savedAnswer` (nullable) |

`savedAnswer` = stored answer rows (non-null text); if IN_PROGRESS, the autosaved draft overrides them.
```json
{"attemptId":"<uuid>","assessmentId":"<uuid>","assessmentTitle":"Quiz 1","courseId":"<uuid>","status":"IN_PROGRESS","startedAt":"2026-01-01T00:00:00Z","deadlineAt":null,"submittedAt":null,"draftRevision":2,"questions":[{"id":"<uuid>","questionOrder":1,"questionType":"ESSAY","content":"Explain","optionsJson":null,"points":5.00,"savedAnswer":"draft text"}]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 404 | `ATTEMPT_NOT_FOUND` / `ASSESSMENT_NOT_FOUND` | unknown ids |
| 403 | `FORBIDDEN_ATTEMPT` | attempt belongs to another user |
| 403 | `ASSESSMENT_FORBIDDEN` | no longer enrolled / lacks `assessment:take` |

**Logic:**
1. `findById` attempt -> 404; owner check -> 403.
2. Load assessment -> 404; `assessment:take` -> 403.
3. Load questions, saved answer rows, and (if IN_PROGRESS) overlay `AttemptDraftService.load`.
4. Return with `draftRevision`. No deadline/expiry check and no PUBLISHED check.

**Backend techniques:** read-only transaction, no locks.

### `PUT /api/v1/attempts/{attemptId}/answers`
**Purpose:** Autosave the answers typed so far (replaces the whole draft).
**Access:** attempt owner and `assessment:take` (`AssessmentAccess.requireStudent` in `AttemptDraftService.save`).
**Request**
- Path: `attemptId` UUID.
- Body `SaveDraftRequest`:

| field | type | required | validation/limits |
|---|---|---|---|
| `revision` | int | yes | `@NotNull`, `@Min(0)`; the revision the client last saw |
| `answers` | array | yes | `@NotNull`, max 500 items, each valid |
| `answers[].questionId` | UUID | yes | must belong to this assessment, no duplicates |
| `answers[].answerText` | string | no | max 20000; null stored as "" |

```json
{"revision":0,"answers":[{"questionId":"<uuid>","answerText":"4"}]}
```
**Success response:** 200, `DraftSavedResponse`: `revision` (int, = request revision + 1; send it next) and `savedAt` (ISO-8601, server time). Nothing about answers is returned.
```json
{"revision":1,"savedAt":"2026-01-01T00:05:00Z"}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | body constraints |
| 400 | `INVALID_QUESTION` | questionId not in the assessment |
| 400 | `DUPLICATE_QUESTION_ANSWER` | same questionId twice |
| 403 | `FORBIDDEN_ATTEMPT` | not the owner |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:take` |
| 404 | `ATTEMPT_NOT_FOUND` / `ASSESSMENT_NOT_FOUND` | unknown |
| 409 | `ATTEMPT_NOT_IN_PROGRESS` | status is SUBMITTED/GRADED |
| 409 | `ATTEMPT_EXPIRED` | `deadlineAt` before `now - grace` |
| 409 | `DRAFT_REVISION_CONFLICT` | stale `revision`; response adds property `currentRevision` (int) |

**Logic:**
1. `findById` attempt -> 404; owner -> 403.
2. Load assessment -> 404; `assessment:take` -> 403.
3. Validate answers against the question set (400s above), serialise to JSON map `{questionId: text}`.
4. One conditional native UPDATE (`saveDraft`): set `draft_answers`, `draft_revision + 1`, `draft_saved_at` WHERE `status='IN_PROGRESS'` AND `draft_revision = :revision` AND (`deadline_at IS NULL` OR `deadline_at >= now - grace`). 1 row -> 200 with `revision + 1`.
5. 0 rows: re-read the attempt and report, in order: not IN_PROGRESS -> `ATTEMPT_NOT_IN_PROGRESS`; expired -> `ATTEMPT_EXPIRED`; else `DRAFT_REVISION_CONFLICT` with `currentRevision`.

**Backend techniques:** optimistic concurrency via a conditional atomic UPDATE on `draft_revision` (V22), no row lock; deadline policy `AttemptDeadlinePolicy` (grace `app.assessment.submit-grace-seconds`, default 30, negative -> 0); the draft is not graded until submit or the expiry job.

### `GET /api/v1/assessments/{assessmentId}/attempts`
**Purpose:** List attempts of an assessment for grading.
**Access:** `assessment:grade` (course creator, or INSTRUCTOR with `can_grade`); `requireCoursePermission`.
**Request**
- Path: `assessmentId` UUID.
- Query: `status` enum IN_PROGRESS/SUBMITTED/GRADED (optional); `page` default 0 (negative -> 0); `size` default 20, clamped 1..50.

**Success response:** 200, `PageResponse<AttemptSummaryResponse>`; no answers or keys. Fields per item: `attemptId`, `assessmentId`, `studentId`, `studentName`, `studentUsername` (null when the account no longer exists), `status`, `offlineSync` (bool), `score`, `startedAt`, `deadlineAt`, `submittedAt`. Ordered by `submittedAt` DESC nulls last, then `startedAt` DESC.
```json
{"content":[{"attemptId":"<uuid>","assessmentId":"<uuid>","studentId":"<uuid>","studentName":"Demo Learner","studentUsername":"demo.learner","status":"SUBMITTED","offlineSync":false,"score":3.00,"startedAt":"2026-01-01T00:00:00Z","deadlineAt":null,"submittedAt":"2026-01-01T00:10:00Z"}],"page":{"size":20,"number":0,"totalElements":1,"totalPages":1}}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 404 | `ASSESSMENT_NOT_FOUND` | unknown id |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:grade` |
| 400 | `VALIDATION_ERROR` | bad `status` value or UUID |

**Logic:**
1. Load assessment -> 404.
2. Permission `assessment:grade` -> 403.
3. Page request with sort `submittedAt` desc nulls last, `startedAt` desc.
4. Query with or without `status`; map.

**Backend techniques:** nulls-last ordering (`Sort.Order.desc("submittedAt").nullsLast()`) so open attempts do not float above gradable ones in PostgreSQL; read-only transaction.

### `GET /api/v1/attempts/{attemptId}/grading`
**Purpose:** Show a grader the full attempt: answers, keys, earned points, feedback.
**Access:** `assessment:grade`; `requireCoursePermission`. A grader cannot open their own attempt here.
**Request**
- Path: `attemptId` UUID. No body.

**Success response:** 200, `AttemptResultResponse` with scores and keys forced on (any attempt status, including IN_PROGRESS): `attemptId`, `assessmentId`, `assessmentTitle`, `courseId`, `status`, `totalScore` (= attempt score), `maxPoints` (= assessment total), `submittedAt`, `studentId`, `studentName`, `studentUsername`, `version` (send it back as `expectedVersion` when grading), `details[]` (`questionId`, `questionOrder`, `questionType`, `content`, `studentAnswer`, `correctAnswer`, `explanation`, `earnedPoints`, `maxPoints`, `instructorFeedback`). Keys are included.
```json
{"attemptId":"<uuid>","assessmentId":"<uuid>","assessmentTitle":"Quiz 1","courseId":"<uuid>","status":"SUBMITTED","totalScore":1.00,"maxPoints":6.00,"submittedAt":"2026-01-01T00:10:00Z","details":[{"questionId":"<uuid>","questionOrder":1,"questionType":"ESSAY","content":"Explain","studentAnswer":"text","correctAnswer":null,"explanation":null,"earnedPoints":null,"maxPoints":5.00,"instructorFeedback":null}],"studentId":"<uuid>","studentName":"Demo Learner","studentUsername":"demo.learner","version":1}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 404 | `ATTEMPT_NOT_FOUND` / `ASSESSMENT_NOT_FOUND` | unknown |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:grade` |
| 403 | `CANNOT_GRADE_OWN_ATTEMPT` | the attempt belongs to the caller |

**Logic:**
1. Load attempt -> 404, assessment -> 404.
2. Permission `assessment:grade` -> 403; own attempt -> 403 `CANNOT_GRADE_OWN_ATTEMPT`.
3. Build result with scores, keys, student names and version.

**Backend techniques:** read-only, no locks.

### `POST /api/v1/attempts/{attemptId}/submit`
**Purpose:** Submit the attempt: store answers, auto-grade MULTIPLE_CHOICE, mark SUBMITTED or GRADED.
**Access:** attempt owner and `assessment:take`; checked before the locks.
**Request**
- Path: `attemptId` UUID.
- Body `SubmitAttemptRequest`: `answers` array (required, max 500), each `questionId` UUID (required) and `answerText` string (max 20000, null -> ""). Body is required but `answers` may be empty (the saved draft then fills in).

```json
{"answers":[{"questionId":"<uuid>","answerText":"4"}]}
```
**Success response:** 200, `AttemptResultResponse` (fields as in grading view; `studentId`, `studentName`, `studentUsername` and `version` are null for the learner). `totalScore`, `earnedPoints` and `instructorFeedback` are shown as soon as the attempt is not IN_PROGRESS, in every mode (owner decision 21/12/2026). `correctAnswer` and `explanation` are shown only for PRACTICE; for GRADED they stay null. An attempt with an essay that is not graded yet has status `SUBMITTED`, shows the points scored so far in `totalScore`, and has `earnedPoints` null for the ungraded essay; the client tells it from a final result by `status`. Repeating submit on an already SUBMITTED/GRADED attempt returns the current result with 200 (idempotent).
```json
{"attemptId":"<uuid>","assessmentId":"<uuid>","assessmentTitle":"Quiz 1","courseId":"<uuid>","status":"GRADED","totalScore":1.00,"maxPoints":1.00,"submittedAt":"2026-01-01T00:10:00Z","details":[{"questionId":"<uuid>","questionOrder":1,"questionType":"MULTIPLE_CHOICE","content":"2+2?","studentAnswer":"4","correctAnswer":null,"explanation":null,"earnedPoints":1.00,"maxPoints":1.00,"instructorFeedback":null}]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | body constraints |
| 404 | `ATTEMPT_NOT_FOUND` / `ASSESSMENT_NOT_FOUND` | unknown |
| 403 | `FORBIDDEN_ATTEMPT` | not the owner |
| 400 | `ASSESSMENT_NOT_PUBLISHED` | assessment not PUBLISHED |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:take` |
| 409 | `ATTEMPT_EXPIRED` | deadline before `now - grace` |
| 400 | `INVALID_QUESTION` | questionId not in the assessment |
| 400 | `DUPLICATE_QUESTION_ANSWER` | duplicate questionId |

**Logic:**
1. Note the arrival time, then read only ids (no entity cached): assessment of the attempt -> 404; owner -> 403 `FORBIDDEN_ATTEMPT`; `assessment:take` -> 403.
2. Lock assessment row `FOR UPDATE` -> 404.
3. Lock attempt row `FOR UPDATE` (waits) and load it -> 404.
4. Assessment PUBLISHED -> 400.
5. If attempt not IN_PROGRESS: return existing result (step ends here).
6. `deadlines.isExpired(attempt, arrivalTime)` -> 409, so waiting for the locks never makes a timely submit late.
7. Validate request answers (unknown/duplicate question -> 400).
8. Final answers = saved draft overlaid by request answers; `AttemptScorer.scoreAndStore` writes one `attempt_answers` row per question (missing = ""), MC scored by trimmed case-insensitive match to key, ESSAY earned = null; `submittedAt = now`; score = MC sum; status SUBMITTED if any ESSAY else GRADED.
9. Return result (visibility rule above).

**Backend techniques:** lock order assessment then attempt (shared with start and the expiry job) avoiding deadlock and serialising against in-flight autosaves; server clock + grace (`AttemptDeadlinePolicy`, default 30 s); `AttemptScorer` shared with `AttemptExpiryService`.

### `PUT /api/v1/attempts/{attemptId}/grade`
**Purpose:** Grade ESSAY answers of a submitted attempt and add feedback.
**Access:** `assessment:grade`; permission is checked before taking the lock.
**Request**
- Path: `attemptId` UUID.
- Body `GradeEssayRequest`:

| field | type | required | validation/limits |
|---|---|---|---|
| `expectedVersion` | long | yes | `@NotNull @Min(0)`; the `version` the grader saw |
| `grades` | array | yes | `@NotEmpty`, no null element, each valid |
| `grades[].questionId` | UUID | yes | must be an ESSAY question of this assessment |
| `grades[].earnedPoints` | decimal | yes | `>= 0.00`, `@Digits(4,2)`, <= question points |
| `grades[].instructorFeedback` | string | no | max 5000 |

```json
{"expectedVersion":1,"grades":[{"questionId":"<uuid>","earnedPoints":4.5,"instructorFeedback":"Good"}]}
```
**Success response:** 200, the grading view: `AttemptResultResponse` with scores and keys forced on (`status` GRADED or SUBMITTED; `totalScore` = recomputed sum; `version` = the new value).
```json
{"attemptId":"<uuid>","assessmentId":"<uuid>","status":"GRADED","totalScore":5.50,"maxPoints":6.00,"submittedAt":"2026-01-01T00:10:00Z","details":[{"questionId":"<uuid>","questionOrder":1,"questionType":"ESSAY","content":"Explain","studentAnswer":"text","correctAnswer":null,"explanation":null,"earnedPoints":4.50,"maxPoints":5.00,"instructorFeedback":"Good"}]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | body constraints |
| 404 | `ATTEMPT_NOT_FOUND` / `ASSESSMENT_NOT_FOUND` | unknown |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:grade` |
| 403 | `CANNOT_GRADE_OWN_ATTEMPT` | the attempt belongs to the caller |
| 409 | `CONCURRENT_UPDATE` | another transaction holds the attempt lock (another grader, a submit or the expiry job; NOWAIT), or stale `@Version` |
| 409 | `GRADE_VERSION_CONFLICT` | `expectedVersion` differs from the attempt's version; the body has `currentVersion` |
| 409 | `ATTEMPT_NOT_GRADABLE` | offline practice record (`offlineSync` true): it has no answer rows and is not a submission |
| 400 | `ATTEMPT_NOT_SUBMITTED` | attempt IN_PROGRESS |
| 400 | `INVALID_QUESTION` | questionId not in the assessment |
| 400 | `NOT_AN_ESSAY_QUESTION` | question is MULTIPLE_CHOICE |
| 400 | `SCORE_EXCEEDS_MAX` | earnedPoints > question points |

**Logic:**
1. Attempt's assessment id (read without a lock) -> 404; load the assessment (no lock) -> 404; permission `assessment:grade` -> 403; own attempt -> 403.
2. `findByIdForGrading` (`FOR NO KEY UPDATE NOWAIT`): lock failure -> 409 `CONCURRENT_UPDATE`; missing -> 404.
3. `offlineSync` attempt -> 409 `ATTEMPT_NOT_GRADABLE`. Status IN_PROGRESS -> 400. `expectedVersion` differs -> 409 `GRADE_VERSION_CONFLICT`.
4. For each grade in order: validate question/type/points; update the answer row if it exists (an online attempt has a row for every question, so a missing row only occurs for an offline record, which step 3 already refused). A failure rolls back the whole transaction.
5. Recompute score = sum of non-null `earned_points`; status GRADED if every answer row has points, else SUBMITTED.
6. Force a version increment (also when only answer points moved), flush, return the grading view.

**Backend techniques:** permission before lock so non-graders cannot hold the lock. Only the attempt row is locked, `FOR NO KEY UPDATE NOWAIT` (`lock.timeout=0` hint on `AssessmentAttemptRepository.findByIdForGrading`): two graders of one attempt never queue, the second gets 409 `CONCURRENT_UPDATE`; graders of different attempts do not interact. The assessment row is not locked because grading no longer depends on any assessment flag. Optimistic `@Version`. Regrading is allowed after the student has seen the score (owner decision 21/12/2026); it is not audited and the student is not notified (KNOWN_ISSUES KI-FINAL-19).

### `GET /api/v1/attempts/{attemptId}/result`
**Purpose:** Show the learner their attempt result.
**Access:** attempt owner and `assessment:take`.
**Request**
- Path: `attemptId` UUID. No body.

**Success response:** 200, `AttemptResultResponse`. Visibility rules: while `status` is `IN_PROGRESS` nothing is revealed (`totalScore`, `earnedPoints`, `instructorFeedback`, `correctAnswer`, `explanation` are all null). Once `status` is `SUBMITTED` or `GRADED`, `totalScore` (the points scored so far), per-question `earnedPoints` and `instructorFeedback` are shown in every mode, so a GRADED attempt shows its score at once after submit (owner decision 21/12/2026; the former "publish grades" step no longer exists). `correctAnswer` and `explanation` are shown only for PRACTICE and stay null for GRADED. An attempt with an ungraded essay is `SUBMITTED`: its `totalScore` is partial and the essay's `earnedPoints` is null until graded, so `status` tells the client whether the result is final. `studentAnswer`, `maxPoints`, `status`, `submittedAt`, `assessmentTitle`, `courseId` are always present (`studentAnswer` null until submitted). A learner who has left the course gets `403 ASSESSMENT_FORBIDDEN` here although the attempt still appears in `GET /api/v1/me/attempts`.
```json
{"attemptId":"<uuid>","assessmentId":"<uuid>","assessmentTitle":"Quiz 1","courseId":"<uuid>","status":"SUBMITTED","totalScore":1.00,"maxPoints":6.00,"submittedAt":"2026-01-01T00:10:00Z","details":[{"questionId":"<uuid>","questionOrder":1,"questionType":"ESSAY","content":"Explain","studentAnswer":"text","correctAnswer":null,"explanation":null,"earnedPoints":null,"maxPoints":5.00,"instructorFeedback":null}]}
```
**Errors**

| HTTP | `code` | when |
|---|---|---|
| 404 | `ATTEMPT_NOT_FOUND` / `ASSESSMENT_NOT_FOUND` | unknown |
| 403 | `FORBIDDEN_ATTEMPT` | not the owner |
| 403 | `ASSESSMENT_FORBIDDEN` | lacks `assessment:take` |

**Logic:**
1. Load attempt -> 404; owner -> 403.
2. Load assessment -> 404; `assessment:take` -> 403.
3. Build the result with the visibility rules above.

**Backend techniques:** read-only, no locks.

### `GET /api/v1/me/attempts`
**Purpose:** The signed-in learner's own attempts across courses, newest first.
**Access:** authenticated. The query is filtered by the caller's user id; no course permission is required.
**Request**
- Query: `courseId` UUID (optional filter), `page` (default 0), `size` (default 20, max 50).

**Success response:** 200, `PageResponse<MyAttemptResponse>`: `attemptId`, `assessmentId`, `assessmentTitle`, `courseId`, `courseTitle`, `type` (PRACTICE/GRADED), `status`, `offlineSync`, `score` (null while IN_PROGRESS and for offline practice records), `maxPoints`, `startedAt`, `submittedAt`, `maxAttempts`, `deadlineAt`. No answers or keys.
```json
{"content":[{"attemptId":"<uuid>","assessmentId":"<uuid>","assessmentTitle":"Quiz 1","courseId":"<uuid>","courseTitle":"Java Programming","type":"GRADED","status":"GRADED","offlineSync":false,"score":1.00,"maxPoints":1.00,"startedAt":"2026-01-01T00:00:00Z","submittedAt":"2026-01-01T00:10:00Z","maxAttempts":1,"deadlineAt":null}],"page":{"size":20,"number":0,"totalElements":1,"totalPages":1}}
```
**Errors:** common only (401; 400 for a malformed `courseId`).
**Logic:**
1. `AttemptHistoryService.listOwn` (read-only): one query joins attempts and assessments, newest `startedAt` first.
2. One `CourseApi.findCourses` call adds the course titles.

**Backend techniques:** constructor projection (`AttemptHistoryRow`) and batched course lookup.

### Background job (no endpoint): `AttemptExpiryService`
`@Scheduled` (`app.assessment.expiry-scan-ms` default 60000, `expiry-initial-delay-ms` default 60000, `app.assessment.expiry-enabled` default true; `AssessmentSchedulingConfig` enables scheduling). Finds up to 100 IN_PROGRESS attempts with `deadline_at < now - grace`, oldest first, for every assessment (the former exemption of published grades is gone). Per attempt, in its own `TransactionTemplate` transaction: lock assessment, lock attempt, re-check open/expired, `AttemptScorer.scoreAndStore` with the saved draft and `submittedAt = deadlineAt`, set `auto_submitted = true`. Failures are logged and retried next scan; a batch that closes nothing ends the scan.

## Module: interaction

Common to all 17 endpoints (verified in `SecurityConfig`, `CurrentUserProvider`, `ApiExceptionHandler`, `Pages`):
- Base path `/api/v1`. None of these routes is in the public lists, so `anyRequest().authenticated()` applies: no or invalid bearer token gives 401 from Spring Security (empty body). `CurrentUserProvider.requireUserId` also throws 401 `UNAUTHENTICATED` if the principal is not a UUID.
- No `@PreAuthorize` is used in this module; all permission checks happen in services (`DiscussionAccess`).
- Platform admin flag = `CurrentUserProvider.isAdmin` (role ADMIN).
- Paging (`Pages.of`): `page` 0-based (missing or negative -> 0); `size` default 20, `size < 1` -> 20, capped at 50. No error for out-of-range values. Page body is Spring `PagedModel`: `{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }`.
- Errors are Problem Details (`type=about:blank`, `title`, `status`, `detail`, `instance`, `code`; validation adds `errors` map field -> message) from `ApiExceptionHandler` (covers package `interaction`). Common rows, not repeated per endpoint unless relevant: 400 `VALIDATION_ERROR` (bean validation, malformed JSON, bad UUID/type in path or query); 409 `CONCURRENT_UPDATE` (`OptimisticLockingFailureException` or `DataIntegrityViolationException`).
- Timestamps are `Instant` (ISO-8601 UTC). IDs are UUIDs.

### Discussion

### `GET /api/v1/lessons/{lessonId}/discussion`
**Purpose:** List the visible root comments of a lesson, each with its visible replies.
**Access:** authenticated; participant rule in `DiscussionAccess.requireParticipant`: platform admin, or enrolled (`LearningApi.isEnrolled`), or course team member (`CourseApi.isCourseTeamMember`, owner or assistant). Works on a hidden course (no hidden check on read).
**Request**
- Path: `lessonId` (UUID). Query: `page` (int, default 0), `size` (int, default 20, max 50).
- No body.
**Success response:** 200, `PagedModel<CommentResponse>`.

| field | type | note |
|---|---|---|
| id, lessonId, parentId (null for root), authorId | UUID | |
| content | string | |
| edited | boolean | true after an edit |
| createdAt, updatedAt | timestamp | |
| replies | CommentResponse[] | one level; empty for replies |

```json
{ "content": [ { "id": "<uuid>", "lessonId": "<uuid>", "parentId": null, "authorId": "<uuid>",
  "content": "Question", "edited": false, "createdAt": "2026-10-29T09:00:00Z", "updatedAt": "2026-10-29T09:00:00Z",
  "replies": [ { "id": "<uuid>", "lessonId": "<uuid>", "parentId": "<root uuid>", "authorId": "<uuid>",
  "content": "Answer", "edited": false, "createdAt": "2026-10-29T09:05:00Z", "updatedAt": "2026-10-29T09:05:00Z", "replies": [] } ] } ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 } }
```
**Errors**

| HTTP | code | when |
|---|---|---|
| 404 | `LESSON_NOT_FOUND` | `CourseApi.findLessons` has no such lesson |
| 403 | `DISCUSSION_FORBIDDEN` | caller is not admin, enrolled learner or course team member |

**Logic:**
1. Read-only transaction (`DiscussionService.list`).
2. `requireLesson` (lesson -> `LessonRef` with courseId), then `requireParticipant`.
3. Query roots: `lesson_id = ? AND parent_id IS NULL AND status = VISIBLE ORDER BY created_at ASC`, paged.
4. One query for replies of all roots on the page (`parent_id IN (...) AND status = VISIBLE`, oldest first), grouped by parent; roots without replies get `[]`.
**Backend techniques:** paging by root comment only (replies are not counted in `totalElements`); batch fetch of replies to avoid N+1; soft-deleted comments filtered by `status`.

### `POST /api/v1/lessons/{lessonId}/discussion`
**Purpose:** Post a root comment, or a reply when `parentCommentId` is set.
**Access:** authenticated; `DiscussionAccess.requireWritableParticipant` (participant as above AND course not hidden).
**Request**
- Path: `lessonId` (UUID).

| field | type | required | validation |
|---|---|---|---|
| content | string | yes | `@NotBlank`, max 5000; trimmed before saving |
| parentCommentId | UUID | no | must be a VISIBLE root comment of the same lesson |

```json
{ "content": "Could you explain the second example?", "parentCommentId": null }
```
**Success response:** 201, `Location: /api/v1/comments/{id}`, body `CommentResponse` (fields as above, `replies` = `[]`).
```json
{ "id": "<uuid>", "lessonId": "<uuid>", "parentId": null, "authorId": "<caller uuid>", "content": "...", "edited": false,
  "createdAt": "2026-10-29T09:00:00Z", "updatedAt": "2026-10-29T09:00:00Z", "replies": [] }
```
**Errors**

| HTTP | code | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | blank/too long content; or `parentCommentId` missing, removed, belongs to another lesson, or is itself a reply (`errors.parentCommentId` = "must be a visible root comment of the same lesson") |
| 404 | `LESSON_NOT_FOUND` | unknown lesson |
| 403 | `DISCUSSION_FORBIDDEN` | not admin/enrolled/team |
| 403 | `COURSE_HIDDEN` | `CourseRef.visibility` is HIDDEN |

**Logic:**
1. Transaction (class-level `@Transactional` on `DiscussionService`).
2. `requireLesson`; `requireWritableParticipant` (participant check first, then hidden check via `courseApi.findCourse`; missing course counts as not hidden).
3. If `parentCommentId` set: load with `FOR SHARE` (so a concurrent removal of the root also sees this reply), require visible, same lesson, `parentId == null`; else 400.
4. Save comment (`course_id` copied from the lesson, content trimmed, `createdAt` from `Clock`).
5. If a reply: `NotificationService.notifyCommentReply` creates a `COMMENT_REPLY` notification for the parent's author in the same transaction, unless the replier is the parent's author. Title "New reply to your comment", message = excerpt (200 chars, ends with an ellipsis when cut), link `/courses/{courseId}/lessons/{lessonId}/discussion`, referenceId = new comment id. No preference gate (type is not switchable).
**Backend techniques:** single transaction for comment + notification (both commit or roll back together).

### `PATCH /api/v1/comments/{commentId}`
**Purpose:** The author edits the content of their own visible comment.
**Access:** authenticated; author only (`comment.authorId == caller`, checked in `DiscussionService.edit`), plus still a participant of a non-hidden course (`requireWritableParticipant`). Admin flag does not bypass the author rule.
**Request**
- Path: `commentId` (UUID).

| field | type | required | validation |
|---|---|---|---|
| content | string | yes | `@NotBlank`, max 5000; trimmed |

```json
{ "content": "Updated question" }
```
**Success response:** 200, `CommentResponse` with `edited=true`, new `updatedAt`, `replies` = `[]` (replies are not loaded on edit).
```json
{ "id": "<uuid>", "lessonId": "<uuid>", "parentId": null, "authorId": "<uuid>", "content": "Updated question",
  "edited": true, "createdAt": "2026-10-29T09:00:00Z", "updatedAt": "2026-10-29T09:30:00Z", "replies": [] }
```
**Errors**

| HTTP | code | when |
|---|---|---|
| 404 | `COMMENT_NOT_FOUND` | unknown or REMOVED comment |
| 403 | `COMMENT_FORBIDDEN` | caller is not the author ("You can only edit your own comment") |
| 403 | `DISCUSSION_FORBIDDEN` | author is no longer enrolled/team member (and not admin) |
| 403 | `COURSE_HIDDEN` | course is hidden |

**Logic:**
1. Transaction. Load comment, filter visible, else 404.
2. Author check (403 before participant check).
3. `requireWritableParticipant(comment.courseId)`.
4. `comment.edit(trimmed, now)`: sets content, `updatedAt`, `edited = true`; flushed at commit (dirty checking).
**Backend techniques:** optimistic locking: `comments.version` column (V3) is mapped with `@Version` in `CommentEntity`; a concurrent change surfaces as 409 `CONCURRENT_UPDATE`.

### `DELETE /api/v1/comments/{commentId}`
**Purpose:** Soft-delete a comment, as its author or as a moderator.
**Access:** authenticated; the author, OR a moderator: platform admin, or a user whose course roles hold `discussion:moderate` (`DiscussionAccess.isModerator` -> `AccessPolicy.allows(courseApi.courseRolesOf(...), DISCUSSION_MODERATE)`). Permission granted by V21 to `COURSE_ADMIN` (owner) and `INSTRUCTOR` (teaching assistant). No participant or hidden-course condition for delete.
**Request**
- Path: `commentId` (UUID). No body.
**Success response:** 204, empty body.
**Errors**

| HTTP | code | when |
|---|---|---|
| 404 | `COMMENT_NOT_FOUND` | unknown or already REMOVED |
| 403 | `COMMENT_FORBIDDEN` | neither author nor moderator ("You can only delete your own comment") |

**Logic:**
1. Transaction. Load visible comment, else 404.
2. Compute `moderator`; reject if not author and not moderator.
3. `CommentRemovalService.remove`: `status=REMOVED`, `removedAt`, `removedBy`, `updatedAt`; if it is a root comment, the root is flushed first (it waits for a reply being posted) and then all VISIBLE replies are removed with the same actor and time. Row is kept.
4. If moderator and the author is a different user: `COMMENT_REMOVED` notification to the author ("Your comment was removed", message "A moderator removed this comment.", no link, referenceId = comment id). A moderator deleting their own comment sends nothing. Replies' authors are not notified.
**Backend techniques:** soft hide (`status` column, `removed_by`); permission-based moderation (`discussion:moderate`) instead of owner-only `canManageCourse`.

### `POST /api/v1/comments/{commentId}/reports`
**Purpose:** Report a visible comment to administrators.
**Access:** authenticated; must be a participant (`requireParticipant`: admin, enrolled or course team); cannot report own comment.
**Request**
- Path: `commentId` (UUID).

| field | type | required | validation |
|---|---|---|---|
| reason | string | yes | `@NotBlank`, max 1000; trimmed |

```json
{ "reason": "Insulting other learners" }
```
**Success response:** 201, `Location: /api/v1/comments/{commentId}/reports/{reportId}`, body `ReportResponse`.

| field | type |
|---|---|
| id, commentId | UUID |
| reason | string |
| status | string, `OPEN` on creation (`OPEN`/`RESOLVED`/`DISMISSED`) |
| createdAt | timestamp |

```json
{ "id": "<uuid>", "commentId": "<uuid>", "reason": "Insulting other learners", "status": "OPEN", "createdAt": "2026-10-29T10:15:30Z" }
```
**Errors**

| HTTP | code | when |
|---|---|---|
| 404 | `COMMENT_NOT_FOUND` | unknown or REMOVED |
| 403 | `DISCUSSION_FORBIDDEN` | caller not a participant |
| 400 | `CANNOT_REPORT_OWN_COMMENT` | caller is the author |
| 409 | `ALREADY_REPORTED` | caller already has an OPEN report on this comment (pre-check or unique index race) |

**Logic:**
1. Transaction. Load visible comment, else 404.
2. `requireParticipant`; then own-comment check; then `existsByCommentIdAndReporterIdAndStatus(OPEN)`.
3. Save report and `flush()` inside try; a `DataIntegrityViolationException` that is a unique violation of `uq_content_reports_open` (V15) becomes 409 `ALREADY_REPORTED`; any other integrity error propagates (-> 409 `CONCURRENT_UPDATE`).
4. No notification at report time; the reporter gets `REPORT_RESOLVED` later from the admin flow (`NotificationService.notifyReportResolved`).
**Backend techniques:** partial unique index as the final arbiter of a race (`UniqueViolations.isViolationOf` inspects the cause chain for SQLSTATE 23505 and index name).

## Announcements
### `POST /api/v1/instructor/courses/{courseId}/announcements`
**Purpose:** The course owner publishes an announcement and notifies enrolled learners.
**Access:** authenticated; course owner only: `DiscussionAccess.requireCourseManager` -> `CourseApi.canManageCourse` (backed by `course:update`, held by `COURSE_ADMIN`). Teaching assistants and platform admins (unless owner) are refused.
**Request**
- Path: `courseId` (UUID).

| field | type | required | validation |
|---|---|---|---|
| title | string | yes | `@NotBlank`, max 200; trimmed |
| content | string | yes | `@NotBlank`, max 10000; trimmed |

```json
{ "title": "Midterm room changed", "content": "The exam moves to room B2." }
```
**Success response:** 201, `Location: /api/v1/courses/{courseId}/announcements/{id}`, body `AnnouncementResponse`.

| field | type |
|---|---|
| id, courseId, authorId | UUID |
| title, content | string |
| createdAt | timestamp |

```json
{ "id": "<uuid>", "courseId": "<uuid>", "authorId": "<uuid>", "title": "Midterm room changed",
  "content": "The exam moves to room B2.", "createdAt": "2026-10-29T10:15:30Z" }
```
**Errors**

| HTTP | code | when |
|---|---|---|
| 404 | `COURSE_NOT_FOUND` | course does not exist |
| 403 | `NOT_COURSE_TEAM` | caller is not the owner ("Only the course owner can do this") |
| 409 | `COURSE_HIDDEN` | the course is HIDDEN |

**Logic:**
1. Transaction. `requireCourseManager`: course existence first (404), then ownership (403). A HIDDEN course -> 409 `COURSE_HIDDEN`.
2. Save `course_announcements` row.
3. `EnrolmentRecipients.ofCourse`: every ACTIVE or COMPLETED learner in one query (`LearningApi.findEnrolledUserIds`), filtered by `UserApi.activeUserIds` (locked/deleted accounts dropped).
4. `NotificationService.notifyCourseAnnouncement`: `NotificationPreferenceGate.audienceFor` removes users with `course_announcements = false`; one `COURSE_ANNOUNCEMENT` notification per remaining user via a single `saveAll` (title cut to 200, message = 200-char excerpt of content, link `/courses/{courseId}/announcements`, referenceId = announcement id). The author is not excluded unless not enrolled.
5. Email copy: users in the audience with `email_enabled = true` get `EmailNotifier.send` registered as an after-commit hook; failures are logged and swallowed. Default `LoggingEmailNotifier` sends nothing, only logs type and recipient count at DEBUG.
**Backend techniques:** announcement and all notifications in one transaction; JDBC batching via `saveAll`; preference gate before delivery; after-commit email through `TransactionSynchronization` (Go: a post-commit hook).

### `GET /api/v1/courses/{courseId}/announcements`
**Purpose:** List the announcements of a course, newest first.
**Access:** authenticated; participant rule (`requireParticipant`: admin, enrolled, or course team). Hidden courses are still readable.
**Request**
- Path: `courseId` (UUID). Query: `page` (default 0), `size` (default 20, max 50).
**Success response:** 200, `PagedModel<AnnouncementResponse>` ordered by `created_at DESC`.
```json
{ "content": [ { "id": "<uuid>", "courseId": "<uuid>", "authorId": "<uuid>", "title": "Midterm room changed",
  "content": "The exam moves to room B2.", "createdAt": "2026-10-29T10:15:30Z" } ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 } }
```
**Errors**

| HTTP | code | when |
|---|---|---|
| 404 | `COURSE_NOT_FOUND` | unknown course (checked first) |
| 403 | `DISCUSSION_FORBIDDEN` | caller not admin/enrolled/team (code name reused for announcements) |

**Logic:**
1. Read-only transaction. Course existence, then `requireParticipant`, then paged query `findByCourseIdOrderByCreatedAtDesc`.
**Backend techniques:** paging limits via `Pages.of`.

## Deadline reminders

### `POST /api/v1/instructor/courses/{courseId}/deadline-reminders`
**Purpose:** The course owner creates a deadline that learners are reminded about 24 hours before.
**Access:** authenticated; course owner only (`requireCourseManager`, as for announcements).
**Request**
- Path: `courseId` (UUID).

| field | type | required | validation |
|---|---|---|---|
| title | string | yes | `@NotBlank`, max 200; trimmed |
| dueAt | ISO-8601 instant | yes | `@NotNull`; must be after now plus one scan interval (`app.interaction.deadline-scan-ms`, default 1 hour) |

```json
{ "title": "Assignment 3", "dueAt": "2026-11-05T23:59:00Z" }
```
**Success response:** 201, `Location: /api/v1/instructor/courses/{courseId}/deadline-reminders/{id}`, body `DeadlineReminderResponse`.

| field | type | note |
|---|---|---|
| id, courseId | UUID | |
| title | string | |
| dueAt, createdAt | timestamp | |
| remindedAt | timestamp or null | null until the scan delivered it |

```json
{ "id": "<uuid>", "courseId": "<uuid>", "title": "Assignment 3", "dueAt": "2026-11-05T23:59:00Z",
  "createdAt": "2026-10-29T10:15:30Z", "remindedAt": null }
```
**Errors**

| HTTP | code | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | bean validation, or `dueAt` not in the future |
| 400 | `DEADLINE_TOO_SOON` | `dueAt` is within the minimum lead time; the body has `errors.dueAt` and `minimumLeadSeconds` |
| 404 | `COURSE_NOT_FOUND` | unknown course |
| 403 | `NOT_COURSE_TEAM` | caller not the owner |
| 409 | `COURSE_HIDDEN` | the course is HIDDEN |

**Logic:**
1. Transaction. `requireCourseManager` (404 then 403).
2. Course not HIDDEN; `dueAt` after now and after now plus the scan interval.
3. Save the reminder (`reminded_at` and `claimed_at` null). No notification now; the scheduled sender handles delivery (see below).
**Backend techniques:** scheduled sender `DeadlineReminderService.sendDueSoonReminders` (`@Scheduled`, enabled by `InteractionSchedulingConfig` `@EnableScheduling`; `app.interaction.deadline-scan-ms` default 3600000, `app.interaction.deadline-initial-delay-ms` default 60000). Each scan, with window `[now, now+24h]`:
  1. Claim (own `REQUIRES_NEW` transaction, `DeadlineReminderClaims.claimDue`): the due rows (`reminded_at IS NULL AND due_at BETWEEN now AND now+24h AND (claimed_at IS NULL OR claimed_at < now-15min)`, ordered by `due_at`, `LIMIT 50 FOR UPDATE SKIP LOCKED`) are picked once in a `MATERIALIZED` CTE and marked `claimed_at = now`. Concurrent instances get disjoint rows. Loops in batches of 50 until empty.
  2. Deliver, one `REQUIRES_NEW` transaction per reminder: the row is read again and locked; nothing is sent if it was deleted, moved out of the window or its course is HIDDEN (the last two are looked at again when the claim is stale). Recipients = `EnrolmentRecipients.ofCourse`; `NotificationPreferenceGate` drops users with `deadline_reminders = false`; bulk insert of `DEADLINE_REMINDER` notifications with `ON CONFLICT (user_id, reference_id) WHERE type='DEADLINE_REMINDER' DO NOTHING` (index `uk_notifications_deadline_reminder`, V14); then `reminded_at = now`. Title "Deadline approaching: {title}" (cut to 200), message "Due at {dueAt}", link `/courses/{courseId}/deadlines`, referenceId = reminder id. Email copy after commit for users with `email_enabled`.
  3. A failed delivery rolls back only itself, is logged, and stays claimed; it is retried once its claim is older than 15 minutes (`STALE_CLAIM`). A reminder whose `dueAt` is already past when first seen (outside the window) is never sent.

### `GET /api/v1/instructor/courses/{courseId}/deadline-reminders`
**Purpose:** List the reminders of a course, latest due date first.
**Access:** authenticated; course owner only.
**Request**
- Path: `courseId`. Query: `page` (default 0), `size` (default 20, max 50).
**Success response:** 200, `PagedModel<DeadlineReminderResponse>` ordered by `due_at DESC` (sent and unsent both included).
```json
{ "content": [ { "id": "<uuid>", "courseId": "<uuid>", "title": "Assignment 3", "dueAt": "2026-11-05T23:59:00Z",
  "createdAt": "2026-10-29T10:15:30Z", "remindedAt": null } ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 } }
```
**Errors**

| HTTP | code | when |
|---|---|---|
| 404 | `COURSE_NOT_FOUND` | unknown course |
| 403 | `NOT_COURSE_TEAM` | caller not the owner |

**Logic:**
1. Read-only transaction; `requireCourseManager`; paged query `findByCourseIdOrderByDueAtDesc`.

### `PATCH /api/v1/instructor/courses/{courseId}/deadline-reminders/{reminderId}`
**Purpose:** Partially update the title and/or due date of a reminder that has not been sent.
**Access:** authenticated; course owner only.
**Request**
- Path: `courseId`, `reminderId` (UUID).

| field | type | required | validation |
|---|---|---|---|
| title | string | no | max 200 and not blank (`@Pattern`, message "must not be blank"); trimmed; absent/null keeps value |
| dueAt | ISO-8601 instant | no | if present must be after now; absent/null keeps value |

```json
{ "dueAt": "2026-11-06T23:59:00Z" }
```
**Success response:** 200, `DeadlineReminderResponse` (as in create) after the update. An empty body `{}` is accepted and changes nothing.
**Errors**

| HTTP | code | when |
|---|---|---|
| 400 | `VALIDATION_ERROR` | blank/too long title, or `dueAt` not in the future (`errors.dueAt`) |
| 400 | `DEADLINE_TOO_SOON` | a new `dueAt` within the minimum lead time |
| 404 | `COURSE_NOT_FOUND` | unknown course |
| 403 | `NOT_COURSE_TEAM` | caller not the owner |
| 409 | `COURSE_HIDDEN` | the course is HIDDEN (deleting a reminder stays allowed) |
| 404 | `DEADLINE_REMINDER_NOT_FOUND` | no reminder with this id in this course |
| 409 | `DEADLINE_REMINDER_ALREADY_SENT` | `reminded_at` is set |

**Logic:**
1. Transaction. `requireCourseManager`, course not HIDDEN. Validate `dueAt` if present.
2. Single guarded native statement `UPDATE ... SET title = COALESCE(:title,title), due_at = COALESCE(:dueAt,due_at) WHERE id AND course_id AND reminded_at IS NULL`.
3. If 0 rows changed: look up by id + course; found -> 409 `DEADLINE_REMINDER_ALREADY_SENT`, else 404 `DEADLINE_REMINDER_NOT_FOUND`.
4. Reload and return.
**Backend techniques:** check-and-write in one SQL statement, so an edit cannot slip in after the scan marked the reminder sent. Only `reminded_at` is guarded: a reminder that is claimed but not yet marked reminded can still be edited.

### `DELETE /api/v1/instructor/courses/{courseId}/deadline-reminders/{reminderId}`
**Purpose:** Delete a reminder that has not been sent.
**Access:** authenticated; course owner only.
**Request**
- Path: `courseId`, `reminderId`. No body.
**Success response:** 204, empty body.
**Errors**

| HTTP | code | when |
|---|---|---|
| 404 | `COURSE_NOT_FOUND` | unknown course |
| 403 | `NOT_COURSE_TEAM` | caller not the owner |
| 404 | `DEADLINE_REMINDER_NOT_FOUND` | no such reminder in this course |
| 409 | `DEADLINE_REMINDER_ALREADY_SENT` | already reminded |

**Logic:**
1. Transaction. `requireCourseManager`.
2. `DELETE ... WHERE id AND course_id AND reminded_at IS NULL`; 0 rows -> same 404/409 disambiguation as PATCH.
**Backend techniques:** guarded single-statement delete (same reason as PATCH).

## Notifications

Notification types (`NotificationType`, DB check in V3): `COMMENT_REPLY`, `COMMENT_REMOVED`, `REPORT_RESOLVED`, `COURSE_ANNOUNCEMENT`, `DEADLINE_REMINDER`, `COURSE_HIDDEN`, `ACCOUNT_STATUS`, `COURSE_COMPLETED`. Only the last three are created by events (see the techniques of the list endpoint). Only `DEADLINE_REMINDER` and `COURSE_ANNOUNCEMENT` pass the preference gate.

### `GET /api/v1/notifications`
**Purpose:** List the caller's notifications, newest first.
**Access:** authenticated; scoped to the caller by `user_id` in the query (no way to read another user's).
**Request**
- Query: `unreadOnly` (boolean, optional; only literal true filters, null/absent = false), `page` (default 0), `size` (default 20, max 50).
**Success response:** 200, `PagedModel<NotificationResponse>`.

| field | type | note |
|---|---|---|
| id | UUID | |
| type | string | a `NotificationType` name |
| title | string | max 200 |
| message | string or null | max 1000 |
| link | string or null | app-relative path |
| referenceId | UUID or null | comment, announcement, reminder, report or course id depending on type |
| createdAt | timestamp | |
| readAt | timestamp or null | |

```json
{ "content": [ { "id": "<uuid>", "type": "COMMENT_REPLY", "title": "New reply to your comment", "message": "Sure, see minute 4.",
  "link": "/courses/<courseId>/lessons/<lessonId>/discussion", "referenceId": "<uuid>",
  "createdAt": "2026-10-29T09:05:00Z", "readAt": null } ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 } }
```
**Errors:** only the common ones (400 for a non-boolean `unreadOnly`, 401).
**Logic:**
1. Read-only transaction. `unreadOnly=true` -> `findByUserIdAndReadAtIsNullOrderByCreatedAtDesc`, else `findByUserIdOrderByCreatedAtDesc`.
**Backend techniques:** notifications are produced elsewhere. Event-driven ones: `InteractionEventListener` uses Spring Modulith `@ApplicationModuleListener` for `AdminEvents.CourseHiddenByAdmin` (COURSE_HIDDEN to owner), `AdminEvents.AccountStatusChanged` (ACCOUNT_STATUS) and `LearningEvents.CourseCompleted` (COURSE_COMPLETED). Delivery is at-least-once through the `event_publication` registry (V7): unfinished publications are republished on restart (`republish-outstanding-events-on-restart: true` in application.yaml) and, while running, by `EventPublicationMaintenance.resubmitIncomplete` (publications older than `app.events.resubmit-older-than`, default 5m, every `app.events.resubmit-ms` default 5 min, first run after `app.events.resubmit-initial-delay-ms` 5 min); `purgeCompleted` deletes completed publications older than `app.events.completed-retention` (default 7d) every `app.events.purge-ms` (1 h). Both jobs are on unless `app.events.maintenance-enabled=false`. Idempotency: `NotificationInserts.insertOnce` inserts with `ON CONFLICT (user_id, dedup_key) WHERE dedup_key IS NOT NULL DO NOTHING` (`uk_notifications_dedup_key`, V14), key = `kind:subjectId:occurredAt`.

### `GET /api/v1/notifications/unread-count`
**Purpose:** Return the number of unread notifications for the badge.
**Access:** authenticated; own notifications only.
**Request:** no params, no body.
**Success response:** 200, `{ "count": long }`.
```json
{ "count": 4 }
```
**Errors:** common only (401).
**Logic:**
1. Read-only transaction; `countByUserIdAndReadAtIsNull(userId)`.

### `PATCH /api/v1/notifications/{notificationId}/read`
**Purpose:** Mark one of the caller's notifications as read (idempotent).
**Access:** authenticated; ownership checked in `NotificationService.markRead` (`notification.userId == caller`).
**Request**
- Path: `notificationId` (UUID). No body.
**Success response:** 200, `NotificationResponse` (fields as above) with `readAt` set; an already-read notification keeps its original `readAt`.
```json
{ "id": "<uuid>", "type": "COURSE_ANNOUNCEMENT", "title": "...", "message": "...", "link": "/courses/<uuid>/announcements",
  "referenceId": "<uuid>", "createdAt": "2026-10-29T10:15:30Z", "readAt": "2026-10-29T11:00:00Z" }
```
**Errors**

| HTTP | code | when |
|---|---|---|
| 404 | `NOTIFICATION_NOT_FOUND` | unknown id, or it belongs to another user (same answer, no leak) |

**Logic:**
1. Transaction. `findById`, filter by owner, else 404.
2. `markRead(now)`: sets `readAt` only if null; persisted by dirty checking at commit.

### `POST /api/v1/notifications/read-all`
**Purpose:** Mark all of the caller's unread notifications as read.
**Access:** authenticated; own notifications only.
**Request:** no params, no body.
**Success response:** 200 (not 204), body `{ "count": int }` = number of rows changed (reuses `UnreadCountResponse`, so `count` here is "updated", not "unread").
```json
{ "count": 4 }
```
**Errors:** common only (401).
**Logic:**
1. Transaction. One JPQL bulk update `set readAt = :now where userId = :userId and readAt is null`; returns affected row count. Idempotent: a second call returns `{ "count": 0 }`.

## Notification preferences

### `GET /api/v1/notification-preferences`
**Purpose:** Return the caller's notification switches.
**Access:** authenticated; any account, own row only (`user_id` = caller from the token).
**Request:** no params, no body.
**Success response:** 200, `NotificationPreferencesResponse`.

| field | type | note |
|---|---|---|
| deadlineReminders | boolean | default true |
| courseAnnouncements | boolean | default true |
| emailEnabled | boolean | default false |
| updatedAt | timestamp or null | null when the user never changed anything |

```json
{ "deadlineReminders": true, "courseAnnouncements": true, "emailEnabled": false, "updatedAt": null }
```
**Errors:** common only (401).
**Logic:**
1. Read-only transaction. `findById(userId)`; if no row, return in-memory defaults (`NotificationPreferenceEntity.defaultsFor`). Reading never inserts.

### `PATCH /api/v1/notification-preferences`
**Purpose:** Partially change the caller's notification switches.
**Access:** authenticated; own row only.
**Request**

| field | type | required | validation |
|---|---|---|---|
| deadlineReminders | boolean | no | null/absent keeps the value |
| courseAnnouncements | boolean | no | null/absent keeps the value |
| emailEnabled | boolean | no | null/absent keeps the value |

No `@Valid`/size rules. There is no `inApp` field: in-app notifications cannot be switched off. Unknown JSON fields: no override found in application.yaml, so the Spring Boot default (ignored) applies (Unverified at runtime). A missing body or malformed JSON gives 400 `VALIDATION_ERROR`; `{}` is valid and only bumps `updatedAt`.
```json
{ "emailEnabled": true }
```
**Success response:** 200, full `NotificationPreferencesResponse` (as in GET, `updatedAt` set).
```json
{ "deadlineReminders": true, "courseAnnouncements": true, "emailEnabled": true, "updatedAt": "2026-10-29T10:15:30Z" }
```
**Errors:** common only (400 malformed body, 401, 409 `CONCURRENT_UPDATE` is not expected because of the atomic upsert).
**Logic:**
1. Transaction. `NotificationPreferenceRepository.upsert`: one native `INSERT ... ON CONFLICT (user_id) DO UPDATE` using `COALESCE(param, stored)`; for a new row nulls take defaults (true, true, false). `updatedAt = CURRENT_TIMESTAMP` (database clock, not `Clock` bean).
2. Re-read the row with `findById` and return it.
**Backend techniques:** atomic upsert (two first PATCH calls of a new user cannot collide on the primary key); `NotificationPreferenceGate` reads these rows (batched `findAllById`, 500 ids per query) when announcements or deadline reminders are created: users with the type switched off get no notification; users with `emailEnabled` also get an `EmailNotifier` call after commit. No foreign key from `notification_preferences.user_id` to users (V21).

# Data Model — User (Account) Module

> **Schema status.** The tables and the SQL in section 4 match Flyway V1–V25. `users` and `refresh_tokens` are created in V1, `password_reset_tokens` in V2, V10 adds `users.auth_version` and V24 adds `refresh_tokens.revoked_reason`. There is no ERD image for this module; section 1 is a text sketch derived from the SQL.

Module: `user` (the Account module in the use cases) · Tables: `users`, `refresh_tokens`, `password_reset_tokens` · Version 2026-12-23 (schema updated to V25)

The module stores the identity of an account, the hashes of its refresh tokens and the hashes of its password-reset tokens. Roles inside a course are not stored here (Course module); the permission matrix is described in [rbac-data-model.md](rbac-data-model.md). The project runs on PostgreSQL 17 (`docker-compose.yml`, CI); this document was not checked against a running database (it was written from the migrations and the code without running a database).

## 1. Relationships (text sketch)

```
users 1 ──< N refresh_tokens          (refresh_tokens.user_id -> users.id, NO ACTION)
users 1 ──< N password_reset_tokens   (password_reset_tokens.user_id -> users.id, ON DELETE CASCADE)
```

Other modules hold foreign keys to `users (id)` in their own tables (V3, V4, V5, V6: `courses`, `course_team_members`, `enrolments`, `sync_operations`, `audit_entries`, `user_preferences`, and others); those are documented in the data model of the owning module.

## 2. Notes on the tables

- Every id is a UUID. The entities generate UUID version 7 in the application (`@UuidGenerator(VERSION_7)`); the SQL default `gen_random_uuid()` (V1) applies only to inserts that bypass JPA. `password_reset_tokens.id` has no SQL default (V2).
- All timestamps are `TIMESTAMPTZ`, stored and exchanged in UTC.
- Raw secrets are never stored: `password_hash` is a BCrypt hash, and `token_hash` in both token tables is the SHA-256 hex digest (64 characters) of a 32-byte random token (`RefreshTokenService.hash`, reused by `PasswordResetService`). Hashing is deterministic so a token is found with one indexed lookup.
- No table here has a `version` column. Concurrency is handled by conditional UPDATE statements (see the writers below), not by optimistic locking.

## 3. Tables

### users

One row per account. `platform_role` is `USER` or `ADMIN` and `status` is `ACTIVE` or `LOCKED`; both are stored as the enum constant name (`@Enumerated(STRING)`). The client cannot choose them at registration: `RegisterService` leaves the defaults `USER` and `ACTIVE`. An `ADMIN` is created only by `AdminSeeder` at startup from `app.admin.*` environment variables (idempotent, skipped when unset); no API creates one.

- **Soft delete.** `deleted_at` is NULL while the account is alive. The entity carries `@SQLRestriction("deleted_at IS NULL")`, so every JPA query ignores a soft-deleted account. The partial unique indexes `uq_users_username` and `uq_users_email` apply to live rows only, so a soft-deleted account frees its username and email. No code in `src/main` sets `deleted_at`; who deletes an account (operators by SQL or a future feature) is not verified (Unverified).
- **Uniqueness.** Username is unique case-insensitively (`lower(username)`); email is unique exactly as typed (case-sensitive). `RegisterService` checks first and also translates a violation of `uq_users_email` or `uq_users_username` into 409 `EMAIL_ALREADY_EXISTS` / `USERNAME_ALREADY_EXISTS` when two requests race.
- **Session version.** `auth_version` (V10, `INT NOT NULL DEFAULT 0`) is copied into the `ver` claim of the access token; `AccountStateFilter` rejects a token whose version differs. It is incremented by `UserRepository.bumpAuthVersion`, one atomic `SET auth_version = auth_version + 1`, on: password change (`ChangePasswordService`), password reset (`PasswordResetService.resetPassword`) and lock by an administrator (`AccountAdministrationService.changeStatus` with `LOCKED`). Unlock changes only `status`; it does not bump the version. The entity maps the column with `updatable = false`, so a flush of a stale entity can never roll the counter back.
- `updated_at` is set by Hibernate (`@UpdateTimestamp`) on every entity update; PostgreSQL does not refresh it itself (no trigger). A native `bumpAuthVersion` goes through JPQL and does not touch `updated_at` (Unverified: not checked by a test).
- Written by: `RegisterService` (insert), `AdminSeeder` (insert of the ADMIN), `ChangePasswordService` and `PasswordResetService` (`password_hash`, `auth_version`), `AccountAdministrationService` (`status`, `auth_version`). `LoginService` only reads; it writes no "last login" column.

### refresh_tokens

One row per issued refresh token (one per session or device). `revoked_at` is NULL while the token is usable; it is set on rotation, logout, reuse detection, password change, password reset and lock, together with `revoked_reason` (V24: `ROTATED`, `LOGOUT`, `PASSWORD_CHANGED`, `PASSWORD_RESET`, `ACCOUNT_LOCKED`, `REUSE_DETECTED`; NULL for rows revoked before V24).

- Issued by `RefreshTokenService.issue` at login and at every refresh; `expires_at` is now plus `refreshTokenTtl` (seven days per the comment in `TokenCleanupService`; the configured value is not verified here, Unverified).
- **Rotation.** `RefreshService.refresh` revokes the presented token with `revokeIfActive` (`UPDATE ... WHERE id = ? AND revoked_at IS NULL`) and issues a new one. Of two simultaneous refreshes, exactly one updates a row; the other is treated as reuse.
- **Reuse detection.** Presenting a token that was revoked as `ROTATED` (or has no recorded reason) revokes every active token of that user with reason `REUSE_DETECTED` and answers 401 `INVALID_REFRESH_TOKEN`. A token revoked for another reason is only refused; other sessions stay. The method is `@Transactional(noRollbackFor = ApiException.class)` so the revocation is committed despite the exception. Refresh, logout, password change and lock first lock the account row (`FOR NO KEY UPDATE`), so they are ordered against each other.
- **Logout** (`LogoutService`) revokes only the token with the given hash (reason `LOGOUT`), and is idempotent.
- **Locked accounts.** Refresh of a locked account answers 403 `ACCOUNT_LOCKED` and does not consume the token. Locking revokes all tokens (reason `ACCOUNT_LOCKED`) and invalidates unused reset tokens; the revoked tokens stay revoked after an unlock and are only refused, without the reuse effect.
- **Cleanup.** `TokenCleanupService` (scheduled) deletes in batches of 1000 rows whose `expires_at` or `revoked_at` is older than 30 days.
- The foreign key to `users (id)` has no `ON DELETE` action (`NO ACTION`): a `users` row that still has token rows cannot be hard-deleted. Soft delete does not touch it; a soft-deleted user cannot refresh because the `users` lookup fails (401).

### password_reset_tokens

One row per reset link requested through `POST /forgot-password`. `used_at` is NULL while the token is unused.

- Written by `PasswordResetService.requestReset`: for an existing, non-locked account (read again under the account lock) it first invalidates earlier unused tokens (`invalidateActiveOfUser` sets `used_at`), then inserts the new hash with a 30-minute expiry. Unknown or locked emails write nothing and the endpoint still answers 202. The raw token is handed to the email sender after the transaction commits and is never stored (and never published as an event, so it does not reach `event_publication`).
- `resetPassword` is single-use: the token is consumed with `markAsUsedIfActive` (`UPDATE ... WHERE id = ? AND used_at IS NULL`), then the password is changed, all refresh tokens are revoked and `auth_version` is incremented, in one transaction.
- `ChangePasswordService`, a successful reset and an administrator lock also invalidate all unused reset tokens of the user, so an older link cannot overwrite a newer password or be used on a locked account.
- Cleanup: same batch delete as for refresh tokens (`expires_at` or `used_at` older than 30 days).
- Unlike `refresh_tokens`, the foreign key has `ON DELETE CASCADE`.

## 4. Database schema

```sql
-- User (Account) module (UC-ACC-01..05, UC-ADM-01 account side).
-- Current state after Flyway V1..V25 (V1 users and refresh_tokens, V2 password_reset_tokens, V10 auth_version,
-- V24 refresh_tokens.revoked_reason).

CREATE TABLE users (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    username      VARCHAR(30)  NOT NULL,
    email         VARCHAR(255) NOT NULL,
    display_name  VARCHAR(100) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,                       -- BCrypt hash
    platform_role VARCHAR(20)  NOT NULL DEFAULT 'USER',
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at    TIMESTAMPTZ,                                 -- soft delete; NULL = alive
    auth_version  INT          NOT NULL DEFAULT 0,             -- V10: session version (ver claim)
    CONSTRAINT ck_users_username_format CHECK (username ~ '^[A-Za-z0-9_.-]{3,30}$'),
    CONSTRAINT ck_users_platform_role   CHECK (platform_role IN ('USER', 'ADMIN')),
    CONSTRAINT ck_users_status          CHECK (status IN ('ACTIVE', 'LOCKED'))
);
CREATE UNIQUE INDEX uq_users_username ON users (lower(username)) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_users_email    ON users (email)           WHERE deleted_at IS NULL;

CREATE TABLE refresh_tokens (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES users (id),     -- NO ACTION
    token_hash VARCHAR(64) NOT NULL,                           -- SHA-256 hex; raw token never stored
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,                                    -- NULL while usable
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_reason VARCHAR(32),                                -- V24: why the token was revoked
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash),     -- also serves the lookup on /refresh
    CONSTRAINT ck_refresh_tokens_revoked_reason CHECK (
        revoked_reason IS NULL
        OR (revoked_at IS NOT NULL AND revoked_reason IN
            ('ROTATED', 'LOGOUT', 'PASSWORD_CHANGED', 'PASSWORD_RESET', 'ACCOUNT_LOCKED', 'REUSE_DETECTED')))
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);

CREATE TABLE password_reset_tokens (
    id         UUID        PRIMARY KEY,                        -- no SQL default; the entity generates it
    user_id    UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,                           -- SHA-256 hex
    expires_at TIMESTAMPTZ NOT NULL,
    used_at    TIMESTAMPTZ,                                    -- NULL while unused
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_password_reset_tokens_hash UNIQUE (token_hash)
);
CREATE INDEX idx_password_reset_tokens_user_id ON password_reset_tokens (user_id);
```

## 5. Invariants and cross-module rules

- Users, `platform_role`, `status` and the token tables are written only by the `user` module. Other modules read accounts through `UserApi` and `AccountAdministration` (ids, display names, status), never through these tables or entities.
- Other modules reference `users (id)` by real foreign keys (V3, V4, V6) and by plain UUID columns (for example `notification_preferences`, V21). This differs from the project rule (CON-10) and is documented in those modules' data models.
- Not enforced by the database (service rules): an administrator is never locked and never locks themselves (Administration module); password length limit of 72 ASCII characters for BCrypt (`VALIDATION_ERROR`); email format.
- Unverified: whether any index on `users` supports the administrator search (`lower(...) LIKE '%text%'`); the V1 index list shows none for that query.

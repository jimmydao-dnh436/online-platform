-- Identity data of the platform; roles inside a course live in the course module.
-- Never edit this file once applied: add a new Vn file instead.

CREATE TABLE users (
    id            UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    username      VARCHAR(30)  NOT NULL,
    email         VARCHAR(255) NOT NULL,
    display_name  VARCHAR(100) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    platform_role VARCHAR(20)  NOT NULL DEFAULT 'USER',
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at    TIMESTAMPTZ,

    CONSTRAINT ck_users_username_format CHECK (username ~ '^[A-Za-z0-9_.-]{3,30}$'),
    CONSTRAINT ck_users_platform_role   CHECK (platform_role IN ('USER', 'ADMIN')),
    CONSTRAINT ck_users_status          CHECK (status IN ('ACTIVE', 'LOCKED'))
);

-- Uniqueness among live accounts only: a soft-deleted account frees its username and email.
CREATE UNIQUE INDEX uq_users_username ON users (lower(username)) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_users_email    ON users (email)           WHERE deleted_at IS NULL;

CREATE TABLE refresh_tokens (
    id         UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    UUID        NOT NULL REFERENCES users (id),
    token_hash VARCHAR(64) NOT NULL, -- SHA-256 hex digest; the raw token is never stored
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,          -- NULL while the token is still usable
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    -- The unique index also serves the lookup by hash on /refresh.
    CONSTRAINT uq_refresh_tokens_hash UNIQUE (token_hash)
);

-- Supports revoking all tokens of one user.
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
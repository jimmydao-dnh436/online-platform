-- Why a refresh token was revoked. Only reuse of a ROTATED token is a theft signal that ends every session.
-- Rows revoked before this migration keep NULL and are treated the strict way.
ALTER TABLE refresh_tokens ADD COLUMN revoked_reason VARCHAR(32);

ALTER TABLE refresh_tokens ADD CONSTRAINT ck_refresh_tokens_revoked_reason CHECK (
    revoked_reason IS NULL
    OR (revoked_at IS NOT NULL AND revoked_reason IN
        ('ROTATED', 'LOGOUT', 'PASSWORD_CHANGED', 'PASSWORD_RESET', 'ACCOUNT_LOCKED', 'REUSE_DETECTED')));

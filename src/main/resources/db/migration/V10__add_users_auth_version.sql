-- Session version of an account. The access token carries it in the "ver" claim and AccountStateFilter rejects a
-- token whose version differs from this column. Changing the password, resetting it or locking the account
-- increments it, so access tokens issued before the event stop working at once instead of at their expiry.
-- DEFAULT 0 backfills every existing row, so no manual data step is needed on upgrade.
ALTER TABLE users ADD COLUMN auth_version INT NOT NULL DEFAULT 0;

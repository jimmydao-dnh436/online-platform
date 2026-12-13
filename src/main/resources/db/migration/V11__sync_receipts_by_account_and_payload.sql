-- OFF-01: a sync receipt belongs to one account and remembers what was sent (UC-OFF-06, FR-OFF-12).
-- V4 made operation_id the global primary key, so one account's receipt answered another account that reused the
-- same UUID, and a reused id was acknowledged whatever its payload. This migration:
--   1. re-keys the table by (user_id, operation_id): the same UUID from two accounts is two independent receipts;
--   2. adds payload_digest, the SHA-256 of the validated operation (see docs/api/learning-api.md section 4.11).
-- Existing rows keep their owner, result and code. They get payload_digest = NULL, meaning "legacy receipt, payload
-- not stored": the service answers DUPLICATE for them and never invents a digest or applies them again.
-- V4 is left untouched. The version number is shared with the other branches, so check for a clash before merging.

-- The V4 primary key got PostgreSQL's default name <table>_pkey. The new key reuses that name.
ALTER TABLE sync_operations DROP CONSTRAINT sync_operations_pkey;
ALTER TABLE sync_operations ADD CONSTRAINT sync_operations_pkey PRIMARY KEY (user_id, operation_id);

-- NULL for legacy rows. A stored value is 64 lowercase hexadecimal characters (SHA-256), so the column can never
-- hold a value the service would not have produced.
ALTER TABLE sync_operations ADD COLUMN payload_digest CHAR(64);
ALTER TABLE sync_operations ADD CONSTRAINT ck_sync_operations_payload_digest
    CHECK (payload_digest IS NULL OR payload_digest ~ '^[0-9a-f]{64}$');

-- idx_sync_operations_user (user_id, processed_at) from V4 is kept as is.

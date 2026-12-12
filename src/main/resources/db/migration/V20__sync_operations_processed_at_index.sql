-- Supports the retention job of the offline-sync receipts (SyncOperationCleanupService): it deletes the receipts
-- whose processed_at is older than a cutoff, in batches. The existing idx_sync_operations_user starts with user_id, so
-- it cannot serve a range scan on processed_at alone and the job would read the whole table for every batch.
-- (The receipts' time column is processed_at; the table has no created_at.)
CREATE INDEX IF NOT EXISTS idx_sync_operations_processed_at ON sync_operations (processed_at);

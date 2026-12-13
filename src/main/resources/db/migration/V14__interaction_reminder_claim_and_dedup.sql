-- P10 (Interaction): make the deadline-reminder job safe to run on several instances at once.

-- 1. claimed_at: the moment a scan took the reminder. The scan claims rows with
--    UPDATE ... WHERE id IN (SELECT ... FOR UPDATE SKIP LOCKED) RETURNING, so two overlapping scans never get the same row.
--    reminded_at stays the "all learners were notified" marker; a claim older than the stale limit with no
--    reminded_at is a crashed worker and is taken again.
ALTER TABLE deadline_reminders ADD COLUMN claimed_at TIMESTAMPTZ;

-- 2. One DEADLINE_REMINDER notification per (recipient, reminder). This is the last line of defence when a stale
--    claim is retaken while the first worker is still alive: the second insert hits ON CONFLICT DO NOTHING.
--    Rows duplicated by the earlier non-atomic job are removed first (the oldest one is kept) or the index
--    could not be created.
DELETE FROM notifications n
USING notifications keep
WHERE n.type = 'DEADLINE_REMINDER'
  AND keep.type = 'DEADLINE_REMINDER'
  AND n.user_id = keep.user_id
  AND n.reference_id = keep.reference_id
  AND n.reference_id IS NOT NULL
  AND (keep.created_at, keep.id) < (n.created_at, n.id);

CREATE UNIQUE INDEX uk_notifications_deadline_reminder
    ON notifications (user_id, reference_id)
    WHERE type = 'DEADLINE_REMINDER';

-- 3. dedup_key: identity of the event that caused a notification, set by the event listeners only. Spring Modulith
--    delivers events at least once, so a replay reaches the listener again; the second insert of the same
--    (user, key) is skipped with ON CONFLICT DO NOTHING. Notifications created by direct calls keep NULL and are
--    not affected (a NULL is never equal to another NULL in a unique index).
ALTER TABLE notifications ADD COLUMN dedup_key VARCHAR(200);

CREATE UNIQUE INDEX uk_notifications_dedup_key
    ON notifications (user_id, dedup_key)
    WHERE dedup_key IS NOT NULL;

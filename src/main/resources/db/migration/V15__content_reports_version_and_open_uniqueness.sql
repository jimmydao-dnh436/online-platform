-- Optimistic locking column for ContentReportEntity (@Version). Two administrators who decide the same report at
-- once now conflict on this column instead of both succeeding. DEFAULT 0 backfills every existing row.
ALTER TABLE content_reports ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- Before the unique index can exist, close the duplicate OPEN reports the old code allowed (check-then-insert
-- without a lock). The oldest OPEN report of each (comment, reporter) pair is kept; every later one is dismissed.
-- resolved_at records when the migration closed the row. resolved_by stays NULL on purpose: no administrator took
-- this decision, and the column has no foreign key that would require one. The note (45 characters) fits
-- resolution_note VARCHAR(500) and tells a moderator why the report was closed.
UPDATE content_reports r
SET status          = 'DISMISSED',
    resolved_at     = now(),
    resolution_note = 'Duplicate open report closed by migration V15'
WHERE r.status = 'OPEN'
  AND EXISTS (SELECT 1
              FROM content_reports o
              WHERE o.comment_id  = r.comment_id
                AND o.reporter_id = r.reporter_id
                AND o.status      = 'OPEN'
                AND (o.created_at, o.id) < (r.created_at, r.id));

-- At most one OPEN report per reporter and comment. Partial, so a reporter may report the same comment again once
-- the earlier report was RESOLVED or DISMISSED. This index is the last line of defence behind the friendly
-- existsBy... check in ReportService.
CREATE UNIQUE INDEX uq_content_reports_open ON content_reports (comment_id, reporter_id) WHERE status = 'OPEN';

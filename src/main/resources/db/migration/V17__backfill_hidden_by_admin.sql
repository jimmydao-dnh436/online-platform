-- Backfill courses.hidden_by_admin for courses an administrator hid before the flag was reliably written.
--
-- Why: V9 added the flag with DEFAULT FALSE and the application sets it only when an administrator hides a course
-- now. A course hidden by an administrator earlier is still HIDDEN with the flag FALSE, so its owner could
-- republish it and undo the moderation, and the administrator could not restore it ("only a course an administrator
-- hid"). The administrator's own hide is recorded in audit_entries (V4), which is the only evidence available.
--
-- Rule: a HIDDEN course whose flag is FALSE gets the flag TRUE when the audit log holds a COURSE_HIDDEN entry for it
-- and no COURSE_RESTORED entry at or after that hide. A restore at the very same instant is treated as "restored"
-- (the ambiguous case is left unflagged, never flagged). It is enough to find one hide without a later restore:
-- if an older hide has no later restore, the newest hide has none either.
--
-- KNOWN RISK (false positive): the log records only the administrator's actions. If an administrator hid a course
-- before V9, the owner then republished it and hid it again herself, no audit entry marks those owner actions, so the
-- course looks "hidden by an administrator" and is flagged although the owner hid it last. The owner then cannot
-- republish it until an administrator restores it. Nothing else in the data can tell the two cases apart. V17 has not
-- been applied anywhere yet, so after upgrading, review the courses it flagged by hand with:
--     SELECT c.id, c.title, c.instructor_id, h.occurred_at AS hidden_at, h.actor_id
--     FROM courses c
--     JOIN audit_entries h ON h.target_id = c.id AND h.action = 'COURSE_HIDDEN' AND h.target_type = 'COURSE'
--     WHERE c.status = 'HIDDEN' AND c.hidden_by_admin = TRUE
--     ORDER BY h.occurred_at DESC;
-- and clear a wrongly flagged course with: UPDATE courses SET hidden_by_admin = FALSE WHERE id = '<course id>';
--
-- What it does not touch: a course the owner hid herself (no audit entry), a course restored after the hide, and the
-- optimistic-lock column "version". Idempotent: the flag = FALSE condition means a second run changes nothing.
-- Never edit this file once applied: add a new Vn file instead.
UPDATE courses c
SET hidden_by_admin = TRUE
WHERE c.status = 'HIDDEN'
  AND c.hidden_by_admin = FALSE
  AND EXISTS (
      SELECT 1
      FROM audit_entries hide
      WHERE hide.action = 'COURSE_HIDDEN'
        AND hide.target_type = 'COURSE'
        AND hide.target_id = c.id
        AND NOT EXISTS (
            SELECT 1
            FROM audit_entries restore
            WHERE restore.action = 'COURSE_RESTORED'
              AND restore.target_type = 'COURSE'
              AND restore.target_id = c.id
              AND restore.occurred_at >= hide.occurred_at
        )
  );

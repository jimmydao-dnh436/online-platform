-- V19: let the audit log record category administration.
--
-- Creating a category and switching it between PUBLIC and PRIVATE are administrator actions (FR-ADM-09), but the
-- CHECK constraints of V4 only allowed six actions and three target types, so the Course module could not audit
-- them. Both constraints are replaced in one migration (one transaction): every existing row already satisfies the
-- wider lists, so no data is changed or lost. The names are the ones PostgreSQL generated for the inline V4 checks;
-- IF EXISTS keeps the script safe on a database where a DBA already renamed them.
-- details are in audit_entry_details and need no change.

ALTER TABLE audit_entries DROP CONSTRAINT IF EXISTS audit_entries_action_check;
ALTER TABLE audit_entries DROP CONSTRAINT IF EXISTS audit_entries_target_type_check;

ALTER TABLE audit_entries ADD CONSTRAINT audit_entries_action_check
    CHECK (action IN ('ACCOUNT_LOCKED', 'ACCOUNT_UNLOCKED', 'COURSE_HIDDEN', 'COURSE_RESTORED',
                      'REPORT_RESOLVED', 'REPORT_DISMISSED', 'CATEGORY_CREATED', 'CATEGORY_VISIBILITY_CHANGED'));

ALTER TABLE audit_entries ADD CONSTRAINT audit_entries_target_type_check
    CHECK (target_type IN ('ACCOUNT', 'COURSE', 'REPORT', 'CATEGORY'));

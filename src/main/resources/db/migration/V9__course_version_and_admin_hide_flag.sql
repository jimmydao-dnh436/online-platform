-- Course metadata versioning (optimistic lock) and the flag that remembers an administrator hide.
-- Existing rows start at version 0 and are not hidden by an administrator.
-- Never edit this file once applied: add a new Vn file instead.

ALTER TABLE courses
    ADD COLUMN version         BIGINT  NOT NULL DEFAULT 0,
    ADD COLUMN hidden_by_admin BOOLEAN NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN courses.version IS 'Optimistic-lock counter, incremented by the application on every real update';
COMMENT ON COLUMN courses.hidden_by_admin IS 'TRUE while the course is HIDDEN by an administrator; the owner cannot change visibility then';

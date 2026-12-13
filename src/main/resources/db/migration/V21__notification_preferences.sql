-- Two independent changes of the Interaction module share this version number.
--
-- 1. Per-user notification switches (FR-INT-10). A user without a row has the defaults, so reading preferences never
--    inserts, and a row only exists after the user changed something. There is deliberately no foreign key to users:
--    Interaction does not reference another module's table (CON-10); a deleted account leaves a harmless row.
CREATE TABLE notification_preferences (
    user_id             UUID        PRIMARY KEY,
    deadline_reminders  BOOLEAN     NOT NULL DEFAULT TRUE,
    course_announcements BOOLEAN    NOT NULL DEFAULT TRUE,
    email_enabled       BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 2. Discussion moderation as a permission. Until now comment removal asked CourseApi.canManageCourse, which is backed
--    by course:update and is owner-only, so a teaching assistant (INSTRUCTOR) could not remove a comment. The decision
--    is that assistants moderate like the owner; a dedicated permission gives them that without also granting
--    course:update (and with it announcements and deadline reminders). V8 and V16 stay untouched.
INSERT INTO permissions (code, scope) VALUES ('discussion:moderate', 'COURSE');

INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('COURSE_ADMIN', 'discussion:moderate'),
    ('INSTRUCTOR',   'discussion:moderate');

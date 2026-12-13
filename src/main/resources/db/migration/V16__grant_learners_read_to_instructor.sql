-- Let teaching assistants (INSTRUCTOR) read the learners' progress of their course (UC-LRN-06, FR-LRN-12).
--
-- Why: the SRS says the learner list is for "the course team", which includes teaching assistants, and the code used
-- to check team membership. CourseLearnersService now asks the permission course:learners:read instead, and the V8
-- seed gives it to COURSE_ADMIN only. Without this row every teaching assistant would silently lose access.
--
-- What it does not change: INSTRUCTOR still holds no course:update, so CourseApi.canManageCourse (announcements,
-- deadline reminders, comment moderation) and the Course authoring checks stay owner-only, and canGrade still comes
-- from the per-assistant can_grade flag.
--
-- V8 is already released and is left untouched. ON CONFLICT DO NOTHING keeps the migration safe to run against a
-- database where someone already inserted the same grant by hand.
-- The version number skips V15, which is reserved for the Admin work; Flyway accepts gaps in version numbers.
INSERT INTO role_permissions (role_code, permission_code)
VALUES ('INSTRUCTOR', 'course:learners:read')
ON CONFLICT (role_code, permission_code) DO NOTHING;

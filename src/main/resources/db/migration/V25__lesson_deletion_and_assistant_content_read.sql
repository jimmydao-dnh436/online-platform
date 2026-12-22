-- Two changes of the Course and Interaction modules.
--
-- 1. A lesson that somebody commented on could not be deleted: fk_comments_lesson (V3) is a foreign key from the
--    Interaction module to a table of the Course module, which CON-10 forbids. The comment rows are kept after their
--    lesson is gone: a discussion is addressed by lesson id, so they are no longer listed, while content reports and
--    moderation keep working through the comment id.
ALTER TABLE comments DROP CONSTRAINT fk_comments_lesson;

-- 2. Teaching assistants read the outline and the lessons of the courses they assist, without write access. A
--    separate read permission gives them that; course:content:update (writing) stays with COURSE_ADMIN alone.
INSERT INTO permissions (code, scope) VALUES ('course:content:read', 'COURSE');

INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('COURSE_ADMIN', 'course:content:read'),
    ('INSTRUCTOR',   'course:content:read');

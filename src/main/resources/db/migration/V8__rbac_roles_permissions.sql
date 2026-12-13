-- Permission-based RBAC core: which role holds which permission lives here and nowhere else.
-- The Java enums RoleCode and Permission (shared.security.rbac) must list exactly these codes and scopes; the
-- application refuses to start when the enums and these tables disagree (RolePermissionRegistry).
--
-- There is no table that assigns a role to a user. Every role is derived from data that already exists:
--   ACCOUNT       every authenticated account (implicit)
--   ADMIN         the ADMIN entry of the JWT "roles" claim (users.platform_role)
--   COURSE_ADMIN  courses.instructor_id (the creator of a course)
--   INSTRUCTOR    a row of course_team_members (a teaching assistant); grading additionally needs can_grade
--   STUDENT       an ACTIVE or COMPLETED enrolment
-- Changing who may do what later is an INSERT or DELETE on role_permissions in a new migration, not an endpoint change.

CREATE TABLE roles (
    code  VARCHAR(40) PRIMARY KEY,
    -- PLATFORM roles apply everywhere; COURSE roles apply to one course at a time.
    scope VARCHAR(10) NOT NULL,

    CONSTRAINT ck_roles_scope CHECK (scope IN ('PLATFORM', 'COURSE'))
);

CREATE TABLE permissions (
    code  VARCHAR(60) PRIMARY KEY,
    scope VARCHAR(10) NOT NULL,

    CONSTRAINT ck_permissions_scope CHECK (scope IN ('PLATFORM', 'COURSE'))
);

CREATE TABLE role_permissions (
    role_code       VARCHAR(40) NOT NULL,
    permission_code VARCHAR(60) NOT NULL,

    CONSTRAINT pk_role_permissions PRIMARY KEY (role_code, permission_code),
    CONSTRAINT fk_role_permissions_role FOREIGN KEY (role_code) REFERENCES roles (code),
    CONSTRAINT fk_role_permissions_permission FOREIGN KEY (permission_code) REFERENCES permissions (code)
);

INSERT INTO roles (code, scope) VALUES
    ('ACCOUNT',      'PLATFORM'),
    ('ADMIN',        'PLATFORM'),
    ('COURSE_ADMIN', 'COURSE'),
    ('INSTRUCTOR',   'COURSE'),
    ('STUDENT',      'COURSE');

INSERT INTO permissions (code, scope) VALUES
    ('course:create',             'PLATFORM'),
    ('enrolment:self',            'PLATFORM'),
    ('category:manage',           'PLATFORM'),
    ('course:moderate',           'PLATFORM'),
    ('course:update',             'COURSE'),
    ('course:content:update',     'COURSE'),
    ('course:visibility',         'COURSE'),
    ('course:team:manage',        'COURSE'),
    ('course:learners:read',      'COURSE'),
    ('learning:study',            'COURSE'),
    ('assessment:create',         'COURSE'),
    ('assessment:update',         'COURSE'),
    ('assessment:publish',        'COURSE'),
    ('assessment:grades:publish', 'COURSE'),
    ('assessment:grade',          'COURSE'),
    ('assessment:take',           'COURSE');

-- Default matrix.
-- INSTRUCTOR (teaching assistant) deliberately has no row: its only power, grading, comes from the per-assistant
-- can_grade flag, which AccessPolicy adds to the role permissions. To make every assistant a grader instead, insert
-- ('INSTRUCTOR', 'assessment:grade') in a new migration.
-- Note on course:update: CourseApi.canManageCourse delegates to course:update and is also called by Interaction for
-- announcements, deadline reminders and comment moderation. Keep course:update limited to COURSE_ADMIN unless
-- teaching assistants should also receive those management powers (or split dedicated interaction permissions first).
INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('ACCOUNT',      'course:create'),
    ('ACCOUNT',      'enrolment:self'),
    ('ADMIN',        'category:manage'),
    ('ADMIN',        'course:moderate'),
    ('COURSE_ADMIN', 'course:update'),
    ('COURSE_ADMIN', 'course:content:update'),
    ('COURSE_ADMIN', 'course:visibility'),
    ('COURSE_ADMIN', 'course:team:manage'),
    ('COURSE_ADMIN', 'course:learners:read'),
    ('COURSE_ADMIN', 'assessment:create'),
    ('COURSE_ADMIN', 'assessment:update'),
    ('COURSE_ADMIN', 'assessment:publish'),
    ('COURSE_ADMIN', 'assessment:grades:publish'),
    ('COURSE_ADMIN', 'assessment:grade'),
    ('STUDENT',      'learning:study'),
    ('STUDENT',      'assessment:take');

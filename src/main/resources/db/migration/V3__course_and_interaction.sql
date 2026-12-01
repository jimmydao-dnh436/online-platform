-- ### COURSE MODULE SCHEMA ###
CREATE TABLE categories (
    id          UUID         PRIMARY KEY,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    status      VARCHAR(20) NOT NULL CHECK (status IN ('PUBLIC', 'PRIVATE')),
    slug        VARCHAR(200) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL,
    created_by  UUID NOT NULL REFERENCES users (id),
    CONSTRAINT uk_categories_slug UNIQUE (slug)
);

CREATE TABLE courses (
    id             UUID           PRIMARY KEY,
    category_id    UUID           NOT NULL REFERENCES categories (id), 
    instructor_id  UUID           NOT NULL REFERENCES users (id),
    title          VARCHAR(200)   NOT NULL,
    sub_title      TEXT,
    slug           VARCHAR(200)   NOT NULL,
    description    TEXT,
    level          VARCHAR(20)    NOT NULL CHECK (level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED')),
    requirements   TEXT,
    thumbnail_url  VARCHAR(500),
    status         VARCHAR(20)    NOT NULL DEFAULT 'DRAFT', --Later states (not initializable): PUBLISHED, HIDDEN
    created_at     TIMESTAMPTZ   NOT NULL,  
    updated_at     TIMESTAMPTZ   NOT NULL,
    published_at   TIMESTAMPTZ,
    CONSTRAINT uk_courses_slug UNIQUE (slug),
    CONSTRAINT fk_courses_instructor FOREIGN KEY (instructor_id) REFERENCES users (id),
    CONSTRAINT fk_courses_category FOREIGN KEY (category_id) REFERENCES categories (id)
);
CREATE INDEX idx_courses_instructor ON courses (instructor_id);
CREATE INDEX idx_courses_status ON courses (status);
CREATE INDEX idx_courses_level ON courses (level);

CREATE TABLE sections (
    id          UUID         PRIMARY KEY,
    course_id   UUID         NOT NULL,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    position    INTEGER      NOT NULL,
    CONSTRAINT uk_sections_course_position UNIQUE (course_id, position),
    CONSTRAINT fk_sections_course FOREIGN KEY (course_id) REFERENCES courses (id) ON DELETE CASCADE
);
CREATE INDEX idx_sections_course ON sections (course_id);

CREATE TABLE lessons (
    id               UUID         PRIMARY KEY,
    id_section       UUID         NOT NULL,
    title            VARCHAR(200) NOT NULL,
    description      TEXT,
    content_type     VARCHAR(20)  NOT NULL CHECK (content_type IN ('VIDEO', 'TEXT' , 'DOCUMENT' , 'SLIDES')),
    content_url      VARCHAR(500),
    content          TEXT,
    duration_seconds INTEGER,
    position         INTEGER      NOT NULL,
    CONSTRAINT uk_lessons_section_position UNIQUE (id_section, position),
    CONSTRAINT fk_lessons_section FOREIGN KEY (id_section) REFERENCES sections (id) ON DELETE CASCADE
);
CREATE INDEX idx_lessons_section ON lessons (id_section);

CREATE TABLE course_team_members (
    id          UUID         PRIMARY KEY,
    course_id   UUID         NOT NULL,
    user_id     UUID         NOT NULL,
    can_grade   BOOLEAN      NOT NULL DEFAULT FALSE,
    added_by    UUID         NOT NULL,
    added_at    TIMESTAMPTZ NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL,
    CONSTRAINT uk_course_team_member UNIQUE (course_id, user_id),
    CONSTRAINT fk_course_team_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_course_team_course FOREIGN KEY (course_id) REFERENCES courses (id) ON DELETE CASCADE
);

CREATE INDEX idx_course_team_user ON course_team_members (user_id);

-- =============================================

-- ### INTERACTION MODULE SCHEMA ###
CREATE TABLE comments (
    id         UUID        PRIMARY KEY,
    lesson_id  UUID        NOT NULL,
    course_id  UUID        NOT NULL,
    author_id  UUID        NOT NULL,
    parent_id  UUID,
    content    TEXT        NOT NULL,
    status     VARCHAR(16) NOT NULL CHECK (status IN ('VISIBLE', 'REMOVED')),
    edited     BOOLEAN     NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    removed_at TIMESTAMPTZ,
    removed_by UUID,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT fk_comments_lesson FOREIGN KEY (lesson_id) REFERENCES lessons (id),
    CONSTRAINT fk_comments_course FOREIGN KEY (course_id) REFERENCES courses (id),
    CONSTRAINT fk_comments_user FOREIGN KEY (author_id) REFERENCES users (id),
    CONSTRAINT fk_comments_parent FOREIGN KEY (parent_id) REFERENCES comments (id) ON DELETE CASCADE
);
CREATE INDEX idx_comments_lesson_created ON comments (lesson_id, created_at);
CREATE INDEX idx_comments_parent         ON comments (parent_id);
CREATE INDEX idx_comments_author         ON comments (author_id);

CREATE TABLE content_reports (
    id              UUID         PRIMARY KEY,
    comment_id      UUID         NOT NULL REFERENCES comments (id) ON DELETE CASCADE,
    reporter_id     UUID         NOT NULL REFERENCES users (id),
    reason          VARCHAR(1000) NOT NULL,
    status          VARCHAR(16)  NOT NULL CHECK (status IN ('OPEN', 'RESOLVED', 'DISMISSED')),
    created_at      TIMESTAMPTZ  NOT NULL,
    resolved_at     TIMESTAMPTZ,
    resolved_by     UUID,
    resolution_note VARCHAR(500)
);
CREATE INDEX idx_content_reports_status_created ON content_reports (status, created_at);
CREATE INDEX idx_content_reports_comment        ON content_reports (comment_id);
CREATE INDEX idx_content_reports_reporter       ON content_reports (reporter_id);

CREATE TABLE notifications (
    id           UUID         PRIMARY KEY,
    user_id      UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type         VARCHAR(32)  NOT NULL CHECK (type IN ('COMMENT_REPLY', 'COMMENT_REMOVED', 'REPORT_RESOLVED', 'COURSE_ANNOUNCEMENT', 'DEADLINE_REMINDER', 'COURSE_HIDDEN', 'ACCOUNT_STATUS', 'COURSE_COMPLETED')),
    title        VARCHAR(200) NOT NULL,
    message      VARCHAR(1000),
    link         VARCHAR(500),
    reference_id UUID,
    created_at   TIMESTAMPTZ  NOT NULL,
    read_at      TIMESTAMPTZ
);
CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at);
CREATE INDEX idx_notifications_user_unread  ON notifications (user_id, read_at);

CREATE TABLE course_announcements (
    id         UUID         PRIMARY KEY,
    course_id  UUID         NOT NULL REFERENCES courses (id),
    author_id  UUID         NOT NULL REFERENCES users (id),
    title      VARCHAR(200) NOT NULL,
    content    TEXT         NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_course_announcements_course_created ON course_announcements (course_id, created_at);

CREATE TABLE deadline_reminders (
    id          UUID         PRIMARY KEY,
    course_id   UUID         NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    created_by  UUID         NOT NULL REFERENCES users (id),
    title       VARCHAR(200) NOT NULL,
    due_at      TIMESTAMPTZ  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    reminded_at TIMESTAMPTZ
);
CREATE INDEX idx_deadline_reminders_due ON deadline_reminders (reminded_at, due_at);
-- Interaction module: lesson discussions, moderation reports, notifications, announcements and reminders.
-- FR-INT-01..12. Users, courses and lessons are referenced by id only (CON-10: no cross-module FK).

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
    CONSTRAINT fk_comments_parent FOREIGN KEY (parent_id) REFERENCES comments (id) ON DELETE CASCADE
);
CREATE INDEX idx_comments_lesson_created ON comments (lesson_id, created_at);
CREATE INDEX idx_comments_parent         ON comments (parent_id);
CREATE INDEX idx_comments_author         ON comments (author_id);

CREATE TABLE content_reports (
    id              UUID         PRIMARY KEY,
    comment_id      UUID         NOT NULL REFERENCES comments (id) ON DELETE CASCADE,
    reporter_id     UUID         NOT NULL,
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
    user_id      UUID         NOT NULL,
    type         VARCHAR(32)  NOT NULL,
    title        VARCHAR(200) NOT NULL,
    message      VARCHAR(1000),
    link         VARCHAR(500),
    reference_id UUID,
    created_at   TIMESTAMPTZ  NOT NULL,
    read_at      TIMESTAMPTZ
);
CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at);
CREATE INDEX idx_notifications_user_unread  ON notifications (user_id, read_at);

CREATE TABLE notification_preferences (
    user_id                      UUID        PRIMARY KEY,
    in_app_enabled               BOOLEAN     NOT NULL DEFAULT TRUE,
    email_enabled                BOOLEAN     NOT NULL DEFAULT TRUE,
    deadline_reminders_enabled   BOOLEAN     NOT NULL DEFAULT TRUE,
    course_announcements_enabled BOOLEAN     NOT NULL DEFAULT TRUE,
    updated_at                   TIMESTAMPTZ NOT NULL
);

CREATE TABLE course_announcements (
    id         UUID         PRIMARY KEY,
    course_id  UUID         NOT NULL,
    author_id  UUID         NOT NULL,
    title      VARCHAR(200) NOT NULL,
    content    TEXT         NOT NULL,
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_course_announcements_course_created ON course_announcements (course_id, created_at);

CREATE TABLE deadline_reminders (
    id          UUID         PRIMARY KEY,
    course_id   UUID         NOT NULL,
    created_by  UUID         NOT NULL,
    title       VARCHAR(200) NOT NULL,
    due_at      TIMESTAMPTZ  NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    reminded_at TIMESTAMPTZ
);
CREATE INDEX idx_deadline_reminders_due ON deadline_reminders (reminded_at, due_at);

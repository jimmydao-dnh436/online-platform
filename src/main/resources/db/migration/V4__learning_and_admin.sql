-- Learning module (UC-LRN-01..06, UC-OFF-04, UC-OFF-06) and Administration module (UC-ADM-05 audit log).
-- Matches docs/data-model/learning-data-model.md and admin-data-model.md and the JPA entities in packages
-- learning.entity and admin.entity: 3 + 2 tables.
-- Users, courses, lessons and reports belong to other modules: referenced by id only, no foreign key (CON-10).
-- The progress percentage is derived from lesson_progress when read (BR-LRN-01); a lesson is completed when
-- completed_at is set. The version number is date based so it never collides with the V1, V2... files of other modules.

CREATE TABLE enrolments (
    id               UUID        PRIMARY KEY,
    user_id          UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    course_id        UUID        NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    status           VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'COMPLETED', 'DROPPED')),
    last_lesson_id   UUID,
    last_accessed_at TIMESTAMPTZ,
    enrolled_at      TIMESTAMPTZ NOT NULL,
    completed_at     TIMESTAMPTZ,
    version          BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_enrolments_user_course UNIQUE (user_id, course_id),
    CONSTRAINT ck_enrolments_completed CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL))
);
CREATE INDEX idx_enrolments_user_status   ON enrolments (user_id, status);
CREATE INDEX idx_enrolments_course_status ON enrolments (course_id, status);

CREATE TABLE lesson_progress (
    id                   UUID        PRIMARY KEY,
    enrolment_id         UUID        NOT NULL REFERENCES enrolments (id) ON DELETE CASCADE,
    lesson_id            UUID        NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,
    position_seconds     INTEGER CHECK (position_seconds >= 0),
    position_percent     INTEGER CHECK (position_percent BETWEEN 0 AND 100),
    furthest_seconds     INTEGER CHECK (furthest_seconds >= 0),
    furthest_percent     INTEGER CHECK (furthest_percent BETWEEN 0 AND 100),
    position_recorded_at TIMESTAMPTZ,
    completed_at         TIMESTAMPTZ,
    version              BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_lesson_progress_enrolment_lesson UNIQUE (enrolment_id, lesson_id)
);

CREATE TABLE sync_operations (
    operation_id UUID        PRIMARY KEY,
    user_id      UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type         VARCHAR(32) NOT NULL CHECK (type IN ('SAVE_POSITION', 'COMPLETE_LESSON')),
    result       VARCHAR(16) NOT NULL CHECK (result IN ('APPLIED', 'DUPLICATE', 'IGNORED', 'REJECTED')),
    code         VARCHAR(64), --Mostly SAVE_POSITION and COMPLETE_LESSON, see docs/api/leaning-api.md
    processed_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_sync_operations_user ON sync_operations (user_id, processed_at);

CREATE TABLE audit_entries (
    id          UUID        PRIMARY KEY,
    actor_id    UUID        NOT NULL REFERENCES users (id),
    action      VARCHAR(32) NOT NULL
                CHECK (action IN ('ACCOUNT_LOCKED', 'ACCOUNT_UNLOCKED', 'COURSE_HIDDEN', 'COURSE_RESTORED',
                                  'REPORT_RESOLVED', 'REPORT_DISMISSED')),
    target_type VARCHAR(16) NOT NULL CHECK (target_type IN ('ACCOUNT', 'COURSE', 'REPORT')),
    target_id   UUID        NOT NULL, --various target, no references required
    reason      VARCHAR(500),
    occurred_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_audit_entries_occurred_at ON audit_entries (occurred_at DESC);
CREATE INDEX idx_audit_entries_action      ON audit_entries (action, occurred_at DESC);
CREATE INDEX idx_audit_entries_target      ON audit_entries (target_id, occurred_at DESC);

CREATE TABLE audit_entry_details (
    audit_entry_id UUID        NOT NULL REFERENCES audit_entries (id),
    detail_key     VARCHAR(32) NOT NULL,
    detail_value   VARCHAR(500),
    PRIMARY KEY (audit_entry_id, detail_key)
);

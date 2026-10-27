-- Learning module (UC-LRN-01..06, UC-OFF-04, UC-OFF-06) and Administration module (UC-ADM-05 audit log).
-- Owners: Nhan, Phuc. Matches the JPA entities in packages learning.entity and admin.entity.
-- Users, courses and lessons are referenced by id only: no foreign key into another module's tables (CON-10).
-- The version number is date based so it never collides with the V1, V2... files of other modules;
-- rename it to the team's numbering if the team prefers.

CREATE TABLE enrolments (
    id                UUID         PRIMARY KEY,
    user_id           UUID         NOT NULL,
    course_id         UUID         NOT NULL,
    status            VARCHAR(16)  NOT NULL CHECK (status IN ('ACTIVE', 'COMPLETED', 'DROPPED')),
    progress_percent  INTEGER      NOT NULL DEFAULT 0 CHECK (progress_percent BETWEEN 0 AND 100),
    completed_lessons INTEGER      NOT NULL DEFAULT 0,
    total_lessons     INTEGER      NOT NULL DEFAULT 0,
    last_lesson_id    UUID,
    last_accessed_at  TIMESTAMPTZ,
    enrolled_at       TIMESTAMPTZ  NOT NULL,
    completed_at      TIMESTAMPTZ,
    left_at           TIMESTAMPTZ,
    version           BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uk_enrolments_user_course UNIQUE (user_id, course_id)
);
CREATE INDEX idx_enrolments_user_status   ON enrolments (user_id, status);
CREATE INDEX idx_enrolments_course_status ON enrolments (course_id, status);

CREATE TABLE lesson_progress (
    id                   UUID        PRIMARY KEY,
    enrolment_id         UUID        NOT NULL REFERENCES enrolments (id) ON DELETE CASCADE,
    lesson_id            UUID        NOT NULL,
    status               VARCHAR(16) NOT NULL CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    position_seconds     INTEGER CHECK (position_seconds >= 0),
    position_percent     INTEGER CHECK (position_percent BETWEEN 0 AND 100),
    furthest_seconds     INTEGER CHECK (furthest_seconds >= 0),
    furthest_percent     INTEGER CHECK (furthest_percent BETWEEN 0 AND 100),
    position_recorded_at TIMESTAMPTZ,
    completed_at         TIMESTAMPTZ,
    updated_at           TIMESTAMPTZ NOT NULL,
    version              BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_lesson_progress_enrolment_lesson UNIQUE (enrolment_id, lesson_id)
);

CREATE TABLE sync_operations (
    operation_id UUID        PRIMARY KEY,
    user_id      UUID        NOT NULL,
    type         VARCHAR(32) NOT NULL,
    result       VARCHAR(16) NOT NULL,
    code         VARCHAR(64),
    processed_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_sync_operations_user ON sync_operations (user_id, processed_at);

CREATE TABLE audit_entries (
    id          UUID        PRIMARY KEY,
    actor_id    UUID,
    action      VARCHAR(64) NOT NULL,
    target_type VARCHAR(32) NOT NULL, --There should be an entity named "target", in that case, this attribute can be dropped.
    target_id   VARCHAR(64) NOT NULL,
    reason      VARCHAR(500),
    occurred_at TIMESTAMPTZ NOT NULL
);
CREATE INDEX idx_audit_entries_occurred_at ON audit_entries (occurred_at);
CREATE INDEX idx_audit_entries_actor       ON audit_entries (actor_id);
CREATE INDEX idx_audit_entries_target      ON audit_entries (target_type, target_id);

CREATE TABLE audit_entry_details (
    audit_entry_id UUID         NOT NULL REFERENCES audit_entries (id) ON DELETE CASCADE,
    detail_key     VARCHAR(64)  NOT NULL,
    detail_value   VARCHAR(500),
    PRIMARY KEY (audit_entry_id, detail_key)
);

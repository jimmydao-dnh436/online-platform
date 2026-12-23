# Data Model — Learning Module

> **Schema status.** The tables and the SQL in section 4 match Flyway V1–V25 (V4 creates the tables, V11 re-keys `sync_operations` and adds `payload_digest`, V20 adds an index on `processed_at`). The ERD image is an earlier snapshot: it predates V11 and the foreign keys of V4 described below.

Module: `learning` · Tables: `enrolments`, `lesson_progress`, `sync_operations` · Version 2026-10-31 (schema updated to V25)

Used by [learning-use-cases.md](../use-cases/learning-use-cases.md) and [API_REFERENCE.md](../api/API_REFERENCE.md). The project runs on PostgreSQL 17 (`docker-compose.yml`, CI).

## 1. ERD (Chen notation)

[DATA_MODEL.md](../final/DATA_MODEL.md#full-entity-relationship-diagram-flyway-v1v25)

The ERD is shared by the Learning module and the Administration module (AUDIT_ENTRY, PERFORMS; see the Administration data model). Its legend and constraints are printed under the diagram and repeated below.

**Constraints and legend of the ERD** (also printed under the diagram):

| | |
|---|---|
| Constraint | Each (USER, COURSE) pair has at most one ENROLMENT. |
| Constraint | A LESSON linked to an ENROLMENT through STUDIES or LAST_STUDIED belongs to the COURSE of that ENROLMENT. |
| Constraint | ProgressPercent = ⌊100 × completed current lessons / current lessons⌋, 0 when the course has no lesson; not stored. |
| Constraint | ENROLMENT.Status = COMPLETED exactly when ENROLMENT.CompletedAt is set; STUDIES.Completed = STUDIES.CompletedAt is set. |
| Constraint | LAST_STUDIED could be derived from STUDIES (latest PositionRecordedAt); it is stored so My Courses can be sorted without reading every STUDIES row. |
| Constraint | AUDIT_ENTRY.TargetType is ACCOUNT, COURSE or REPORT and TargetId is the id of that object in its own module; an AUDIT_ENTRY is never changed or deleted. |
| Legend | Dashed rectangle, rhombus or ellipse = owned by another module (Account, Course); the Learning and Administration modules store only the id. |
| Legend | Dotted ellipse = derived attribute (calculated, not stored). Double ellipse = multivalued attribute. Underlined = key. Double line = total participation. |
| Legend | TEAM_MEMBER.Role = owner, instructor or teaching assistant; every COURSE has exactly one TEAM_MEMBER with Role = owner (its owner). |
| Legend | SECTION is called *chapter* in the use cases and the API (chapters, chapterId). |


## 2. From the ERD to the tables

Mapping follows Elmasri & Navathe, 9.1.

| ERD element | Kind | Becomes |
|---|---|---|
| ENROLMENT | entity | table `enrolments` |
| MAKES (USER – ENROLMENT) | 1:N, total on ENROLMENT | `enrolments.user_id NOT NULL` |
| IN (ENROLMENT – COURSE) | 1:N, total on ENROLMENT | `enrolments.course_id NOT NULL` |
| LAST_STUDIED (ENROLMENT – LESSON) | 1:N, partial | `enrolments.last_lesson_id`, `last_accessed_at` (may be NULL) |
| STUDIES (ENROLMENT – LESSON) | M:N with attributes | table `lesson_progress`, key (`enrolment_id`, `lesson_id`) |
| SYNC_OPERATION | entity | table `sync_operations` |
| SENDS (USER – SYNC_OPERATION) | 1:N, total on SYNC_OPERATION | `sync_operations.user_id NOT NULL`; primary key (`user_id`, `operation_id`) since V11 |
| ENROLMENT.ProgressPercent | derived attribute | not stored: calculated when read (BR-LRN-01) |
| STUDIES.Completed | derived attribute | not stored: `lesson_progress.completed_at IS NOT NULL` |
| USER, COURSE, SECTION, LESSON, HAS, TEAM_MEMBER | other modules (Account, Course) | no table here; referenced by id only |
| AUDIT_ENTRY, PERFORMS | Administration module | tables `audit_entries`, `audit_entry_details` (Administration data model) |

Notes:

- Users, courses and lessons belong to other modules. The JPA entities hold them as plain UUID columns (no associations), but migration V4 declares real cross-module FOREIGN KEYs with `ON DELETE CASCADE`: `enrolments.user_id` -> `users (id)`, `enrolments.course_id` -> `courses (id)`, `lesson_progress.lesson_id` -> `lessons (id)` and `sync_operations.user_id` -> `users (id)`. This differs from the project rule (CON-10) and from the earlier version of this document. `enrolments.last_lesson_id` has no foreign key.
- Every id is a UUID, like in the other modules: `course_id`, `lesson_id` and `last_lesson_id` hold the UUIDs issued by the Course module.
- SECTION in the ERD is called *chapter* in the use cases and the API.
- TEAM_MEMBER (USER – COURSE, with `Role` = owner, instructor or teaching assistant) is the course team. The owner of a course is its TEAM_MEMBER with Role = owner. This module only asks the Course module whether a user is in the team (`isCourseTeamMember`). In the schema the owner is `courses.instructor_id` (course role `COURSE_ADMIN`); teaching assistants are rows of `course_team_members` (course role `INSTRUCTOR`, flag `can_grade`), managed through `/api/v1/instructor/courses/{courseId}/team`. Managing materials stays with the owner.
- The ERD shows only the attributes of USER, COURSE, SECTION and LESSON that this module uses (for example `DisplayName`, `Title`, `ThumbnailUrl`); the other attributes belong to the Account and Course modules.
- Constraint "each (USER, COURSE) pair has at most one ENROLMENT" becomes `UNIQUE (user_id, course_id)`. Constraint "a LESSON linked through STUDIES or LAST_STUDIED belongs to the COURSE of the ENROLMENT" cannot be a FOREIGN KEY because lessons are stored by the Course module; the service checks it on every request (404 `LESSON_NOT_FOUND`).
- `last_lesson_id` and `last_accessed_at` could be derived from `lesson_progress`; they are stored so that My Courses can be sorted without reading every `lesson_progress` row.
- `version` columns are for optimistic locking (409 `CONCURRENT_UPDATE`) and are not in the ERD.

## 3. Tables

### enrolments

One row per (user, course). Status `ACTIVE`, `COMPLETED` or `DROPPED`; `completed_at` is set exactly when the status is `COMPLETED`.

### lesson_progress

One row per (enrolment, lesson) once the lesson was opened. The primary key `id` is a surrogate key used by JPA; the key of STUDIES is kept by `UNIQUE (enrolment_id, lesson_id)`. `position_*` is the newest position (by `position_recorded_at`), `furthest_*` the furthest point ever reached (used for the 90 % rule and for offline sync). A lesson is completed when `completed_at` is set.

### sync_operations

One row per offline operation processed, keyed by (`user_id`, `operationId`) where `operationId` is made on the device, so two accounts may reuse the same UUID (V11). `result` is `APPLIED`, `IGNORED` or `REJECTED`; `code` holds the error code of a rejected operation. A `REJECTED` for `VALIDATION_ERROR` is not stored. The CHECK constraint also allows `DUPLICATE`, but the API returns DUPLICATE as a response status with the stored outcome, and whether a row with that value is ever stored is not verified (Unverified). `payload_digest` is the SHA-256 of the validated operation as 64 lowercase hex characters (CHECK `ck_sync_operations_payload_digest`); it is NULL for receipts that existed before V11, which answer DUPLICATE without a payload check. Rows are written by `SyncOperationExecutor` in one `REQUIRES_NEW` transaction per operation, together with the progress change. `SyncOperationCleanupService` deletes receipts with `processed_at` older than a cutoff in batches; index `idx_sync_operations_processed_at` (V20) serves that scan.

## 4. Database schema

```sql
-- Learning module (UC-LRN-01..06, UC-OFF-04, UC-OFF-06).
-- Mapped from the agreed ERD (Elmasri & Navathe, 9.1). Each column says which ERD element it comes from.
-- Current state after Flyway V1..V25 (V4 created the tables, V11 and V20 changed sync_operations).
-- V4 declares cross-module FOREIGN KEYs to users, courses and lessons (ON DELETE CASCADE); see section 2.
-- Every id is a UUID; course_id, lesson_id and last_lesson_id hold the ids issued by the Course module.

-- Entity ENROLMENT and the 1:N relationships MAKES, IN, LAST_STUDIED (foreign key on the N side)
CREATE TABLE enrolments (
    id               UUID        PRIMARY KEY,                     -- ENROLMENT.Id
    user_id          UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,      -- MAKES  (total participation -> NOT NULL)
    course_id        UUID        NOT NULL REFERENCES courses (id) ON DELETE CASCADE,    -- IN     (total participation -> NOT NULL)
    status           VARCHAR(16) NOT NULL
                     CHECK (status IN ('ACTIVE', 'COMPLETED', 'DROPPED')),   -- ENROLMENT.Status
    last_lesson_id   UUID,                                        -- LAST_STUDIED (partial participation -> NULL allowed)
    last_accessed_at TIMESTAMPTZ,                                 -- LAST_STUDIED.LastAccessedAt
    enrolled_at      TIMESTAMPTZ NOT NULL,                        -- ENROLMENT.EnrolledAt
    completed_at     TIMESTAMPTZ,                                 -- ENROLMENT.CompletedAt
    version          BIGINT      NOT NULL DEFAULT 0,              -- optimistic locking (not in the ERD)
    CONSTRAINT uk_enrolments_user_course UNIQUE (user_id, course_id),               -- one per (user, course)
    CONSTRAINT ck_enrolments_completed CHECK ((status = 'COMPLETED') = (completed_at IS NOT NULL))
);
-- ProgressPercent is derived: computed when read, never stored (BR-LRN-01).
CREATE INDEX idx_enrolments_user_status   ON enrolments (user_id, status);
CREATE INDEX idx_enrolments_course_status ON enrolments (course_id, status);

-- M:N relationship STUDIES -> its own table
CREATE TABLE lesson_progress (
    id                   UUID        PRIMARY KEY,                 -- surrogate key used by JPA
    enrolment_id         UUID        NOT NULL REFERENCES enrolments (id) ON DELETE CASCADE,  -- STUDIES, ENROLMENT side
    lesson_id            UUID        NOT NULL REFERENCES lessons (id) ON DELETE CASCADE,  -- STUDIES, LESSON side (FK to the Course module table)
    position_seconds     INTEGER     CHECK (position_seconds >= 0),               -- STUDIES.PositionSeconds
    position_percent     INTEGER     CHECK (position_percent BETWEEN 0 AND 100),  -- STUDIES.PositionPercent
    furthest_seconds     INTEGER     CHECK (furthest_seconds >= 0),               -- STUDIES.FurthestSeconds
    furthest_percent     INTEGER     CHECK (furthest_percent BETWEEN 0 AND 100),  -- STUDIES.FurthestPercent
    position_recorded_at TIMESTAMPTZ,                             -- STUDIES.PositionRecordedAt
    completed_at         TIMESTAMPTZ,                             -- STUDIES.CompletedAt (Completed = this IS NOT NULL)
    version              BIGINT      NOT NULL DEFAULT 0,          -- optimistic locking (not in the ERD)
    CONSTRAINT uk_lesson_progress_enrolment_lesson UNIQUE (enrolment_id, lesson_id)  -- key of STUDIES
);

-- Entity SYNC_OPERATION and the 1:N relationship SENDS
CREATE TABLE sync_operations (
    operation_id UUID        NOT NULL,                            -- SYNC_OPERATION.OperationId (made by the device)
    user_id      UUID        NOT NULL REFERENCES users (id) ON DELETE CASCADE,  -- SENDS (total participation -> NOT NULL)
    type         VARCHAR(32) NOT NULL CHECK (type IN ('SAVE_POSITION', 'COMPLETE_LESSON')),
    result       VARCHAR(16) NOT NULL CHECK (result IN ('APPLIED', 'DUPLICATE', 'IGNORED', 'REJECTED')),
    code         VARCHAR(64),                                     -- error code when REJECTED
    processed_at TIMESTAMPTZ NOT NULL,
    payload_digest CHAR(64),                                      -- V11: SHA-256 hex, NULL for legacy receipts
    CONSTRAINT sync_operations_pkey PRIMARY KEY (user_id, operation_id),  -- V11 (was operation_id alone in V4)
    CONSTRAINT ck_sync_operations_payload_digest
        CHECK (payload_digest IS NULL OR payload_digest ~ '^[0-9a-f]{64}$')
);
CREATE INDEX idx_sync_operations_user         ON sync_operations (user_id, processed_at);
CREATE INDEX idx_sync_operations_processed_at ON sync_operations (processed_at);  -- V20, retention job
```

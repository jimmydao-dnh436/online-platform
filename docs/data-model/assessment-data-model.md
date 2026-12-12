# Data Model — Assessment Module

> **Schema status.** The tables and the SQL in section 4 match Flyway V1–V22. `assessments`, `assessment_questions`, `assessment_attempts` and `attempt_answers` are created in V6. V12 adds the version columns, the attempt deadline, the nullable `earned_points` and the unique question order. V13 adds `local_attempt_id`. V22 adds the autosave draft columns. No other migration touches these tables (V8 only seeds the `assessment:*` permissions). This document is derived from the migrations and the JPA code; there is no ERD for this module.

Module: `assessment` · Tables: `assessments`, `assessment_questions`, `assessment_attempts`, `attempt_answers` · Schema at V22

The Assessment module stores quizzes of a course (practice or graded), their questions, the attempts of students and the answers of each attempt. Courses, lessons, accounts and enrolments belong to other modules and are reached by id or through their public interfaces (`CourseApi`, `LearningApi`).

## 1. Entities and relationships

| Table | Entity class | Meaning |
|---|---|---|
| `assessments` | `AssessmentEntity` | One quiz of a course, optionally attached to a lesson. |
| `assessment_questions` | `AssessmentQuestionEntity` | One question of an assessment, with its key and points. |
| `assessment_attempts` | `AssessmentAttemptEntity` | One try of a student: online, or an offline practice record. Also holds the autosaved draft. |
| `attempt_answers` | `AttemptAnswerEntity` | One answer row per question, written when an attempt is submitted. |

```
assessments 1 ── N assessment_questions        (FK, ON DELETE CASCADE)
assessments 1 ── N assessment_attempts         (FK, ON DELETE CASCADE)
assessment_attempts 1 ── N attempt_answers     (FK, ON DELETE CASCADE)
assessment_questions 1 ── N attempt_answers    (FK, no ON DELETE action)
```

Cross-module columns carry ids only: `course_id`, `lesson_id` (no FK); `created_by` and `student_id` reference `users (id)` with a real FK (see section 3). The JPA entities hold plain `UUID` fields and no associations at all, even inside the module.

## 2. Enums and CHECK constraints

| Column | Allowed values (CHECK) | Java enum |
|---|---|---|
| `assessments.mode` | `PRACTICE`, `GRADED` (`ck_assessments_mode`) | `AssessmentMode` |
| `assessments.status` | `DRAFT`, `PUBLISHED` (`ck_assessments_status`) | `AssessmentStatus` |
| `assessment_questions.question_type` | `MULTIPLE_CHOICE`, `ESSAY` (`ck_questions_type`) | `QuestionType` |
| `assessment_attempts.status` | `IN_PROGRESS`, `SUBMITTED`, `GRADED` (`ck_attempts_status`) | `AttemptStatus` |

All four are stored as `VARCHAR(20)` with `@Enumerated(EnumType.STRING)`. No other CHECK exists: there is no CHECK on `time_limit_minutes`, `max_attempts`, `points`, `score` or `question_order` (positivity and range are enforced in DTO validation and services only; the DTO rules were not re-read for this document, so treat them as Unverified).

## 3. Tables

### assessments

| Column | Type | Null | Default | Notes |
|---|---|---|---|---|
| `id` | UUID | no | none (UUIDv7 from Hibernate) | PK |
| `course_id` | UUID | no | | Course module id, no FK, indexed |
| `lesson_id` | UUID | yes | | Course module id, no FK; the service checks the lesson belongs to the course |
| `title` | VARCHAR(200) | no | | |
| `description` | TEXT | yes | | |
| `mode` | VARCHAR(20) | no | `'PRACTICE'` | CHECK above |
| `status` | VARCHAR(20) | no | `'DRAFT'` | CHECK above |
| `time_limit_minutes` | INTEGER | yes | | NULL = no time limit |
| `max_attempts` | INTEGER | yes | | NULL = unlimited. `createAssessment` defaults it to 1 for GRADED when the request omits it |
| `total_points` | NUMERIC(6,2) | no | `0` | Sum of the question points, maintained by the services |
| `grades_published` | BOOLEAN | no | `FALSE` | Meaningful for GRADED only; set by `publishGrades` |
| `created_by` | UUID | no | | FK to `users (id)` (cross-module FK, no `ON DELETE`) |
| `created_at` | TIMESTAMPTZ | no | `CURRENT_TIMESTAMP` | `@CreationTimestamp`, not updatable |
| `updated_at` | TIMESTAMPTZ | no | `CURRENT_TIMESTAMP` | `@UpdateTimestamp` |
| `version` | BIGINT | no | `0` | V12; JPA `@Version` |

Index: `idx_assessments_course_id (course_id)`.

### assessment_questions

| Column | Type | Null | Default | Notes |
|---|---|---|---|---|
| `id` | UUID | no | | PK |
| `assessment_id` | UUID | no | | FK to `assessments (id)` ON DELETE CASCADE |
| `question_order` | INTEGER | no | | Unique per assessment (V12) |
| `question_type` | VARCHAR(20) | no | | CHECK above |
| `content` | TEXT | no | | |
| `options_json` | TEXT | yes | | JSON array of strings, at least 2, distinct ignoring case and spaces; only for MULTIPLE_CHOICE |
| `correct_answer` | TEXT | yes | | Must match one option (trimmed, case-insensitive); NULL for ESSAY |
| `explanation` | TEXT | yes | | |
| `points` | NUMERIC(6,2) | no | `1.00` | |

Indexes: `idx_assessment_questions_assessment_id (assessment_id)`; `uq_assessment_questions_order` UNIQUE `(assessment_id, question_order)` (V12). There is no `version` column; the table is protected by the assessment row lock.

### assessment_attempts

| Column | Type | Null | Default | Notes |
|---|---|---|---|---|
| `id` | UUID | no | | PK |
| `assessment_id` | UUID | no | | FK to `assessments (id)` ON DELETE CASCADE |
| `student_id` | UUID | no | | FK to `users (id)` (cross-module FK, no `ON DELETE`) |
| `status` | VARCHAR(20) | no | `'IN_PROGRESS'` | CHECK above |
| `is_offline_sync` | BOOLEAN | no | `FALSE` | TRUE for an offline practice record |
| `score` | NUMERIC(6,2) | yes | | NULL for offline records and open attempts |
| `started_at` | TIMESTAMPTZ | no | `CURRENT_TIMESTAMP` | `@CreationTimestamp`; for offline records this is the server insert time, not the client `startedAt` (Unverified: the client value is only validated, not stored) |
| `submitted_at` | TIMESTAMPTZ | yes | | Submit time; for an auto-submit it is `deadline_at`; for an offline record the client `completedAt` |
| `deadline_at` | TIMESTAMPTZ | yes | | V12; `started_at + time_limit_minutes`, NULL when no limit |
| `version` | BIGINT | no | `0` | V12; JPA `@Version` |
| `local_attempt_id` | UUID | yes | | V13; client-generated id of an offline practice record |
| `draft_answers` | JSONB | yes | | V22; `{"<questionId>": "<answer text>"}`, NULL when nothing saved |
| `draft_revision` | INTEGER | no | `0` | V22; optimistic counter the client echoes back |
| `draft_saved_at` | TIMESTAMPTZ | yes | | V22 |
| `auto_submitted` | BOOLEAN | no | `FALSE` | V22; TRUE when the expiry job closed the attempt |

Indexes:

- `idx_assessment_attempts_assessment_student (assessment_id, student_id)`.
- `uq_assessment_attempts_student_local` UNIQUE `(student_id, local_attempt_id) WHERE local_attempt_id IS NOT NULL` (V13): the same offline item sent twice is recorded once.
- `idx_assessment_attempts_open_deadline (deadline_at) WHERE status = 'IN_PROGRESS' AND deadline_at IS NOT NULL` (V22): serves the expiry scan.

JPA mapping notes: `draft_revision` and `draft_saved_at` are `insertable = false, updatable = false`; Hibernate never writes them, only the native statement `saveDraft` does. `draft_answers` has no field in the entity at all and is read through `findDraftAnswersById`.

### attempt_answers

| Column | Type | Null | Default | Notes |
|---|---|---|---|---|
| `id` | UUID | no | | PK |
| `attempt_id` | UUID | no | | FK to `assessment_attempts (id)` ON DELETE CASCADE |
| `question_id` | UUID | no | | FK to `assessment_questions (id)`, no `ON DELETE` (NO ACTION) |
| `answer_text` | TEXT | yes | | |
| `earned_points` | NUMERIC(6,2) | yes | none | V12 dropped NOT NULL and the default `0`; NULL = an ESSAY answer not graded yet |
| `instructor_feedback` | TEXT | yes | | |

Constraints and indexes: `uq_attempt_answers_attempt_question` UNIQUE `(attempt_id, question_id)`; `idx_attempt_answers_attempt_id (attempt_id)`. No `version` column.

V12 also ran a one-time `UPDATE` that set `earned_points = NULL` for answers of ESSAY questions in attempts that were `SUBMITTED`.

Because `question_id` has no cascade, a question cannot be deleted once an attempt has an answer for it. This is consistent with the service: questions are deleted only while the assessment is DRAFT, and a DRAFT assessment cannot be started, so it has no answers.

## 4. Database schema

```sql
-- Assessment module. Current state after Flyway V1..V22.
CREATE TABLE assessments (
    id                 UUID          PRIMARY KEY,
    course_id          UUID          NOT NULL,                               -- other module, no FK
    lesson_id          UUID,                                                 -- other module, no FK
    title              VARCHAR(200)  NOT NULL,
    description        TEXT,
    mode               VARCHAR(20)   NOT NULL DEFAULT 'PRACTICE',
    status             VARCHAR(20)   NOT NULL DEFAULT 'DRAFT',
    time_limit_minutes INTEGER,
    max_attempts       INTEGER,
    total_points       NUMERIC(6, 2) NOT NULL DEFAULT 0,
    grades_published   BOOLEAN       NOT NULL DEFAULT FALSE,
    created_by         UUID          NOT NULL REFERENCES users (id),
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at         TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version            BIGINT        NOT NULL DEFAULT 0,                     -- V12
    CONSTRAINT ck_assessments_mode   CHECK (mode IN ('PRACTICE', 'GRADED')),
    CONSTRAINT ck_assessments_status CHECK (status IN ('DRAFT', 'PUBLISHED'))
);
CREATE INDEX idx_assessments_course_id ON assessments (course_id);

CREATE TABLE assessment_questions (
    id             UUID          PRIMARY KEY,
    assessment_id  UUID          NOT NULL REFERENCES assessments (id) ON DELETE CASCADE,
    question_order INTEGER       NOT NULL,
    question_type  VARCHAR(20)   NOT NULL,
    content        TEXT          NOT NULL,
    options_json   TEXT,
    correct_answer TEXT,
    explanation    TEXT,
    points         NUMERIC(6, 2) NOT NULL DEFAULT 1.00,
    CONSTRAINT ck_questions_type CHECK (question_type IN ('MULTIPLE_CHOICE', 'ESSAY'))
);
CREATE INDEX idx_assessment_questions_assessment_id ON assessment_questions (assessment_id);
CREATE UNIQUE INDEX uq_assessment_questions_order ON assessment_questions (assessment_id, question_order);  -- V12

CREATE TABLE assessment_attempts (
    id               UUID          PRIMARY KEY,
    assessment_id    UUID          NOT NULL REFERENCES assessments (id) ON DELETE CASCADE,
    student_id       UUID          NOT NULL REFERENCES users (id),
    status           VARCHAR(20)   NOT NULL DEFAULT 'IN_PROGRESS',
    is_offline_sync  BOOLEAN       NOT NULL DEFAULT FALSE,
    score            NUMERIC(6, 2),
    started_at       TIMESTAMPTZ   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    submitted_at     TIMESTAMPTZ,
    deadline_at      TIMESTAMPTZ,                                            -- V12
    version          BIGINT        NOT NULL DEFAULT 0,                       -- V12
    local_attempt_id UUID,                                                   -- V13
    draft_answers    JSONB,                                                  -- V22
    draft_revision   INTEGER       NOT NULL DEFAULT 0,                       -- V22
    draft_saved_at   TIMESTAMPTZ,                                            -- V22
    auto_submitted   BOOLEAN       NOT NULL DEFAULT FALSE,                   -- V22
    CONSTRAINT ck_attempts_status CHECK (status IN ('IN_PROGRESS', 'SUBMITTED', 'GRADED'))
);
CREATE INDEX idx_assessment_attempts_assessment_student ON assessment_attempts (assessment_id, student_id);
CREATE UNIQUE INDEX uq_assessment_attempts_student_local
    ON assessment_attempts (student_id, local_attempt_id) WHERE local_attempt_id IS NOT NULL;  -- V13
CREATE INDEX idx_assessment_attempts_open_deadline
    ON assessment_attempts (deadline_at) WHERE status = 'IN_PROGRESS' AND deadline_at IS NOT NULL;  -- V22

CREATE TABLE attempt_answers (
    id                  UUID          PRIMARY KEY,
    attempt_id          UUID          NOT NULL REFERENCES assessment_attempts (id) ON DELETE CASCADE,
    question_id         UUID          NOT NULL REFERENCES assessment_questions (id),
    answer_text         TEXT,
    earned_points       NUMERIC(6, 2),                                       -- V12: nullable, no default
    instructor_feedback TEXT,
    CONSTRAINT uq_attempt_answers_attempt_question UNIQUE (attempt_id, question_id)
);
CREATE INDEX idx_attempt_answers_attempt_id ON attempt_answers (attempt_id);
```

## 5. State machines

### Assessment status

| From | To | Moved by | Condition |
|---|---|---|---|
| (new) | `DRAFT` | `AssessmentAuthoringService.createAssessment` | Permission `assessment:create`; lesson, if given, belongs to the course |
| `DRAFT` | `PUBLISHED` | `AssessmentAuthoringService.publishAssessment` | Permission `assessment:publish`; at least one question (`EMPTY_ASSESSMENT` otherwise). Publishing an already published assessment is a no-op that returns it |
| `PUBLISHED` | none | | No code path returns to `DRAFT` or deletes an assessment |

`grades_published` is a separate one-way flag: `FALSE` to `TRUE` by `AssessmentExecutionService.publishGrades` (permission `assessment:grades:publish`), refused with `UNGRADED_ATTEMPTS_REMAIN` while any attempt of the assessment is `SUBMITTED`. Nothing sets it back to `FALSE`. The code checks `grades_published` together with `mode = 'GRADED'`; for a PRACTICE assessment the flag is not consulted (Unverified whether `publishGrades` rejects a PRACTICE assessment; the code read does not).

Questions and settings (`updateAssessment`, add, update, delete question) change only while status is `DRAFT`; otherwise `409 ASSESSMENT_LOCKED`. `updateAssessment` does not touch `mode`.

### Attempt status

| From | To | Moved by | Condition |
|---|---|---|---|
| (new) | `IN_PROGRESS` | `AssessmentExecutionService.startAttempt` | Assessment PUBLISHED, student may take, grades not published, `maxAttempts` not reached |
| `IN_PROGRESS` | `GRADED` | `AttemptScorer.scoreAndStore`, called by `submitAttempt` and by `AttemptExpiryService` | No ESSAY question: all points computed |
| `IN_PROGRESS` | `SUBMITTED` | `AttemptScorer.scoreAndStore`, same callers | At least one ESSAY question: essays left with `earned_points = NULL` |
| `SUBMITTED` | `GRADED` | `AssessmentExecutionService.gradeEssayQuestions` | Every answer row has non-NULL `earned_points` |
| `GRADED` or `SUBMITTED` | `SUBMITTED` or `GRADED` | `gradeEssayQuestions` again | Regrading recomputes `score` and the status from the answer rows. No check stops a regrade after grades are published (Unverified as a product rule) |
| (new) | `GRADED` | `AssessmentApiAdapter.recordOfflinePractice` | Offline practice record: `is_offline_sync = TRUE`, `score` NULL, never IN_PROGRESS |

`auto_submitted` is set to TRUE only by `AttemptExpiryService.closeIfExpired` in the same transaction as the status change. A student's submit of an attempt that is no longer IN_PROGRESS returns the stored result and writes nothing.

## 6. Invariants

| Invariant | Enforced by |
|---|---|
| `question_order` is unique within an assessment | DB unique index `uq_assessment_questions_order`; the services pre-check and answer `409 DUPLICATE_QUESTION_ORDER`. Gaps are allowed (delete does not renumber) |
| `total_points` equals the sum of the question `points` | Services only: recomputed in add, update and delete question under the assessment row lock. Not a DB constraint or trigger |
| `total_points` never exceeds 9999.99 (NUMERIC(6,2)) | `QuestionValidator.MAX_TOTAL_POINTS`, checked before saving; `400 TOTAL_POINTS_TOO_LARGE` |
| One answer row per (attempt, question) | DB unique constraint; `AttemptScorer` writes one row for every question of the assessment |
| At most one IN_PROGRESS attempt per student and assessment | Service only. `startAttempt` holds the assessment row lock, looks up the open attempt and returns it (`created = false`) while it is not past its deadline. There is no partial unique index on `(assessment_id, student_id) WHERE status = 'IN_PROGRESS'`. An expired open attempt does not block a new one; it is closed later by the expiry job |
| `maxAttempts` counting | `countByAssessmentIdAndStudentIdAndOfflineSyncFalse`: every online attempt counts whatever its status (IN_PROGRESS, SUBMITTED, GRADED, including auto-submitted ones). Offline practice records (`is_offline_sync = TRUE`) are excluded. `max_attempts` NULL means no limit. Refusal: `403 MAX_ATTEMPTS_EXCEEDED` |
| Offline records exist only for PRACTICE assessments that are PUBLISHED, for enrolled students | `recordOfflinePractice` (rejects GRADED, not enrolled, not published, bad timestamps or score); the score sent by the client is validated but stored as NULL |
| An offline item is recorded once | Unique index on `(student_id, local_attempt_id)` and a pre-lookup returning `duplicate`. A null `localAttemptId` is rejected (`LOCAL_ATTEMPT_ID_REQUIRED`) |
| After `grades_published` on a GRADED assessment no attempt can start, be submitted or be auto-submitted | `startAttempt` (`GRADES_ALREADY_PUBLISHED`), `submitAttempt` (same code), `closeIfExpired` (skips) and `findExpiredOpenIds` (excludes them) |
| A draft is stored only while the attempt is open, not expired and at the expected revision | The single conditional UPDATE `saveDraft`; `draft_revision` increases by 1 per success |
| Answers (`attempt_answers`) are written only at submit or auto-submit | `AttemptScorer`; autosave touches only the draft columns on the attempt row |
| Draft keys name real questions of the assessment | `AttemptDraftService.validated` (service check; the JSONB content has no DB constraint) |
| A submit is accepted until `deadline_at` plus a grace (default 30 s, `app.assessment.submit-grace-seconds`) | `AttemptDeadlinePolicy`, shared by submit, autosave and the expiry scan |

## 7. Who writes each table

| Table | Writer | Operation |
|---|---|---|
| `assessments` | `AssessmentAuthoringService` | insert (`createAssessment`); update `total_points` (`addQuestion`); update `status` (`publishAssessment`) |
| `assessments` | `AssessmentDraftEditingService` | update title, description, time limit, max attempts; update `total_points` (`updateQuestion`, `deleteQuestion`) |
| `assessments` | `AssessmentExecutionService.publishGrades` | update `grades_published` |
| `assessment_questions` | `AssessmentAuthoringService.addQuestion` | insert |
| `assessment_questions` | `AssessmentDraftEditingService` | update, delete (DRAFT only) |
| `assessment_attempts` | `AssessmentExecutionService.startAttempt` | insert IN_PROGRESS with `deadline_at` |
| `assessment_attempts` | `AttemptDraftService.save` (via `saveDraft`) | update only `draft_answers`, `draft_revision`, `draft_saved_at` |
| `assessment_attempts` | `AttemptScorer` (called by `submitAttempt` and `AttemptExpiryService`) | update `status`, `score`, `submitted_at`; the expiry job also sets `auto_submitted` |
| `assessment_attempts` | `AssessmentExecutionService.gradeEssayQuestions` | update `score`, `status` |
| `assessment_attempts` | `AssessmentApiAdapter.recordOfflinePractice` | insert an offline GRADED record |
| `attempt_answers` | `AttemptScorer` | insert one row per question |
| `attempt_answers` | `AssessmentExecutionService.gradeEssayQuestions` | update `earned_points`, `instructor_feedback` |

Authoring and grading permissions (`assessment:create`, `update`, `publish`, `grades:publish`, `grade`, `take`) are seeded in V8 with scope COURSE and checked in the services, not in the database.

## 8. Locking and versioning

| Mechanism | Where | Purpose |
|---|---|---|
| `@Version` `assessments.version` (V12) | `AssessmentEntity` | Optimistic check on every Hibernate UPDATE of an assessment |
| `@Version` `assessment_attempts.version` (V12) | `AssessmentAttemptEntity` | Same for attempts. The native `saveDraft` UPDATE does not increment it |
| `AssessmentRepository.findByIdForUpdate` | `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`; Hibernate on PostgreSQL may emit `FOR NO KEY UPDATE`, Unverified), waits | Taken by `addQuestion`, `publishAssessment`, update/delete question, `updateAssessment`, `startAttempt`, `submitAttempt`, `publishGrades` and `closeIfExpired` |
| `AssessmentAttemptRepository.findByIdForUpdate` | `PESSIMISTIC_WRITE`, waits | Taken by `submitAttempt` and `closeIfExpired`, always after the assessment lock |
| `AssessmentAttemptRepository.findByIdForGrading` | `PESSIMISTIC_WRITE` with `jakarta.persistence.lock.timeout = 0` (NOWAIT) | `gradeEssayQuestions`; a held lock becomes `409 CONCURRENT_UPDATE`. Per its Javadoc the lock is `FOR NO KEY UPDATE NOWAIT` |
| `saveDraft` conditional UPDATE | `WHERE id = ? AND status = 'IN_PROGRESS' AND draft_revision = ? AND (deadline_at IS NULL OR deadline_at >= cutoff)` | Atomic autosave with optimistic `draft_revision`; 0 rows updated is explained by `refusal`: `ATTEMPT_NOT_IN_PROGRESS`, `ATTEMPT_EXPIRED`, or `DRAFT_REVISION_CONFLICT` |

**Lock order.** The assessment row is always locked before the attempt row (`submitAttempt`, `closeIfExpired`; `startAttempt` and `publishGrades` lock only the assessment). A submit or the expiry job therefore reads the draft only after any in-flight autosave has finished, and submit, publish and expiry cannot deadlock. Grading is the exception by design: it locks only the attempt (NOWAIT), then reads and updates its answers, so the order within grading is attempt then answers. Grading does not take the assessment lock, so `publishGrades` and a concurrent regrade are not serialised against each other (Unverified whether this matters; `publishGrades` only checks that no attempt is `SUBMITTED`).

The expiry job runs each attempt in its own transaction (`TransactionTemplate`), selects candidates with `findExpiredOpenIds` (native query, `LIMIT` batch of 100, oldest deadline first) and re-checks status, expiry and `grades_published` after taking both locks. It is controlled by `app.assessment.expiry-enabled` (default true), `expiry-scan-ms` and `expiry-initial-delay-ms`.

## 9. Cross-module rules

- `course_id` and `lesson_id` are ids of the Course module with no FK. Membership is checked through `CourseApi.findLessons`, and roles through `CourseApi.courseRolesOf`.
- Enrolment is read through `LearningApi.isEnrolled`; a student needs the STUDENT role granted by enrolment (or a course role that holds `assessment:take`).
- `created_by` and `student_id` have real FKs to `users (id)` in V6. The project rule (CON-10) says not to add cross-module foreign keys; these two differ from it, like `audit_entries.actor_id` in the Administration module. Deleting a user who has assessments or attempts would be refused by the database (no `ON DELETE`); whether accounts are ever deleted is Unverified.
- Other modules reach this module only through `AssessmentApi` (`getPracticePackage`, `recordOfflinePractice`, implemented by `AssessmentApiAdapter`). `getPracticePackage` exposes the key and the explanation, which is why it is limited to PUBLISHED PRACTICE assessments and enrolled students.
- Deleting a course in the Course module does not cascade into `assessments` (no FK). Whether any event removes assessments of a deleted course is Unverified.

## 10. Unverified items

- DTO-level validation limits (positive `timeLimitMinutes`, `maxAttempts`, `points`, `questionOrder`) were not read; the database has no CHECK for them.
- Whether the stored `started_at` of an offline record should be the client value: the code stores the server insert time.
- The exact lock clause Hibernate emits for `PESSIMISTIC_WRITE` on PostgreSQL (`FOR UPDATE` or `FOR NO KEY UPDATE`).
- Whether regrading after `grades_published`, or `publishGrades` on a PRACTICE assessment, is intended.
- Behaviour on a clean install versus an upgrade of V12 (the `UPDATE` of essay answers) was read only; no database was run for this document.

# Data Model — Offline Module

> **Schema status.** Matches Flyway V1–V23. The Offline module owns **no table** and has no Flyway migration of its own. The only offline-specific schema is one column and one index added by V13 to a table owned by the Assessment module.

Module: `offline` · Tables: none · Schema updated to V23

The Offline module (`OfflineSyncController`, `OfflineGuardService`, DTOs `OfflineSyncRequest` and `OfflineSyncResponse`) is a thin entry point. It checks that the caller is an active account through `UserApi`, then calls the public `AssessmentApi`: `getPracticePackage` to download a practice assessment, and `recordOfflinePractice` to store an attempt that the learner completed offline. It has no repository and no entity. Its data lives in other modules' tables:

| Data | Owner | Table | Described in |
|---|---|---|---|
| Offline practice attempts | Assessment | `assessment_attempts` | [assessment-data-model.md](assessment-data-model.md) |
| Lesson-progress sync operations (`operationId` receipts) | Learning | `sync_operations` | [learning-data-model.md](learning-data-model.md) |

`OfflineGuardService` does not use `sync_operations`; that table serves the Learning sync endpoint (by code read, no reference to it in the `offline` package).

## 1. Offline-specific parts of `assessment_attempts`

Only the columns and constraints that the offline flow relies on are listed. The rest of the table (V6, V12, V22) belongs to the Assessment module.

| Column | Type | Null | Default | Source | Offline meaning |
|---|---|---|---|---|---|
| `local_attempt_id` | `UUID` | yes | none | V13 | Client-generated id of the queued attempt. NULL for attempts made online. |
| `is_offline_sync` | `BOOLEAN` | no | `FALSE` | V6 | Set to TRUE for an attempt created by `recordOfflinePractice`. Entity field `offlineSync`. |
| `score` | `NUMERIC(6,2)` | yes | none | V6 | Stored as NULL for an offline attempt. |
| `status` | `VARCHAR(20)` | no | `'IN_PROGRESS'` | V6 | Stored as `GRADED` for an offline attempt (CHECK `IN_PROGRESS`, `SUBMITTED`, `GRADED`). |
| `submitted_at` | `TIMESTAMPTZ` | yes | none | V6 | Set to the client `completedAt`. |
| `auto_submitted` | `BOOLEAN` | no | `FALSE` | V22 | Means "submitted by the expiry job". Left at FALSE for offline attempts (the flow never sets it). |

Constraint and index added by V13:

```sql
ALTER TABLE assessment_attempts ADD COLUMN local_attempt_id UUID;

CREATE UNIQUE INDEX uq_assessment_attempts_student_local
    ON assessment_attempts (student_id, local_attempt_id)
    WHERE local_attempt_id IS NOT NULL;
```

## 2. Invariants and write rules

- **De-duplication.** The partial unique index makes `(student_id, local_attempt_id)` unique among rows with a non-NULL `local_attempt_id`; many online attempts with NULL are allowed. `recordOfflinePractice` first looks the pair up (`findByStudentIdAndLocalAttemptId`) and returns `DUPLICATE` with the existing attempt id on a hit, so a resent item stores nothing new. The index is the backstop for a race between two requests; the service does not map a race violation to `DUPLICATE`: the second request fails as a whole with `409 CONCURRENT_UPDATE` (`shared.error.ApiExceptionHandler`), items committed before the failing one stay stored, and resending the batch reports them as `DUPLICATE`.
- **`localAttemptId` is mandatory** in the flow: a null value is rejected with `LOCAL_ATTEMPT_ID_REQUIRED` and nothing is written.
- **Score is never trusted.** The client score is validated (0 to the assessment `total_points`, else `INVALID_SCORE`) but the row is saved with `score = NULL`, so the server does not record a self-reported grade as official (comment "D9" in the adapter). The NOT NULL rules of the table do not require a score.
- **Practice only.** `GRADED`-mode assessments are rejected (`OFFLINE_GRADED_SUBMISSION_FORBIDDEN`); the assessment must be `PUBLISHED` and the student enrolled (checked through `LearningApi.isEnrolled`, a direct call, not a SQL join).
- **Timestamps.** `completedAt` must not precede `startedAt` and neither may be in the future beyond a clock allowance; otherwise `INVALID_TIMESTAMPS` or `TIMESTAMP_IN_FUTURE`. Only `completedAt` is stored (`submitted_at`). The row's `started_at` is not set from the client value: `@CreationTimestamp` on the entity stores the server insert time.
- **Answers.** No `attempt_answers` rows are written for an offline attempt.
- **Writer.** Only the Assessment module writes `assessment_attempts`, in `AssessmentApiAdapter.recordOfflinePractice` (`@Transactional`, one transaction per item). `OfflineGuardService` itself has no transaction: each item commits on its own, and a rejected item does not roll back the others.
- **Locking.** The attempt row has a `version` column (V12) used by the Assessment module; the offline insert needs no lock. There is no `version` or locking column owned by the Offline module.
- **Cross-module rule.** The Offline module passes ids and values through `AssessmentApi` and `UserApi`; it holds no foreign key and no JPA association.

## 3. Points to check

- [assessment-data-model.md](assessment-data-model.md)
- A concurrent resend of the same item is answered with `409` instead of `DUPLICATE` (see the de-duplication rule above).

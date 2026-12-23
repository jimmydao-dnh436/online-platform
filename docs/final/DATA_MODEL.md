# Current database model summary

**Source of truth:** `src/main/resources/db/migration/V1__*.sql` through `V25__*.sql` on branch `chore/readme-and-fixes` (23 December 2026). The per-module column-level descriptions are in `docs/data-model/*.md` (linked below). The full V1–V25 Entity-Relationship Diagram is included at the bottom of this document. PostgreSQL 17 is the currently tested engine; JPA schema generation is disabled.

| Area | Tables created by migrations | Later schema changes that matter |
|---|---|---|
| Identity and RBAC ([user](../data-model/user-data-model.md), [rbac](../data-model/rbac-data-model.md)) | `users`, `refresh_tokens`, `password_reset_tokens`, `roles`, `permissions`, `role_permissions` | V10 adds `users.auth_version` to invalidate older sessions after account changes; V24 adds `refresh_tokens.revoked_reason` so that only the replay of a rotated token is treated as theft. |
| Course ([course](../data-model/course-data-model.md)) | `categories`, `courses`, `sections`, `lessons`, `course_team_members` | V9 adds course version and administrator-hide tracking; V18 sanitises stored thumbnail URLs. Categories are retained with PUBLIC/PRIVATE status rather than deleted. |
| Learning ([learning](../data-model/learning-data-model.md)) | `enrolments`, `lesson_progress`, `sync_operations` | V11 makes `(user_id, operation_id)` the receipt key and adds a payload digest; this prevents interpreting the same ID across accounts as one operation. V20 adds an index on `sync_operations.processed_at` for the cleanup job. |
| Assessment/offline practice ([assessment](../data-model/assessment-data-model.md), [offline](../data-model/offline-data-model.md)) | `assessments`, `assessment_questions`, `assessment_attempts`, `attempt_answers` | V12 adds lifecycle/versioning fields; V13 adds a local attempt ID and uniqueness for offline practice replay; V22 adds autosaved answer drafts, the `auto_submitted` flag and an index for the attempt-expiry job on `assessment_attempts` (the submit grace period is configuration, not schema). V23 deprecates `assessments.grades_published` (column kept, unused). `offline` does not own a separate top-level table. |
| Interaction ([interaction](../data-model/interaction-data-model.md)) | `comments`, `content_reports`, `notifications`, `course_announcements`, `deadline_reminders` | V14 adds reminder claim and notification deduplication fields; V15 versions reports and constrains duplicate OPEN reports; V21 adds `notification_preferences`; V25 drops the foreign key from `comments` to `lessons`, so a lesson with comments can be deleted. |
| Administration ([admin](../data-model/admin-data-model.md)) | `audit_entries`, `audit_entry_details` | Administrative actions are recorded here (V19 adds category audit actions); other modules own the underlying users, courses and reports. |
| Accessibility ([accessibility](../data-model/accessibility-data-model.md)) | `user_preferences` | Preferences are keyed to an account. |
| Modulith infrastructure | `event_publication` | V7 stores publication state for transactional event handling/republication. |

V16 adjusts permission mapping so permitted instructors can read the learner list. V17 backfills the administrator-hide flag. V21 also grants the `discussion:moderate` permission (see the rbac data model). V23 deletes the permission `assessment:grades:publish` and its grant. V25 adds the permission `course:content:read` for `COURSE_ADMIN` and `INSTRUCTOR`. V18-V22 were applied successfully by Flyway to an existing demo database on 12 December 2026. These are upgrade migrations, so never edit an earlier migration to describe a new source state. Refer to [the architecture/API map](ARCHITECTURE_AND_API.md) for module ownership and to the migration SQL for exact columns, constraints and foreign keys.


**Known cross-module foreign keys.** Although the project rule is to pass IDs across modules, the V3/V4 (and V6) SQL declares real foreign keys that cross module boundaries, and the JPA entities still hold plain UUID columns. As documented in the data-model files: `audit_entries.actor_id` to `users` (admin); `courses.instructor_id`, `categories.created_by` and `course_team_members.user_id` to `users` (course); `enrolments` and `lesson_progress` to `users`, `courses` and `lessons` with `ON DELETE CASCADE` (learning); `comments` (to courses and users; the key to lessons was dropped in V25), `content_reports`, `notifications` and announcements (interaction); `assessments.created_by` and `assessment_attempts.student_id` to `users` (assessment); `user_preferences.user_id` to `users` with `ON DELETE CASCADE` (accessibility). `offline` holds no foreign key. These deviate from rule CON-10 and remain in the applied migrations, which must not be edited. Consequences for user deletion are described in each file.

## Full Entity-Relationship Diagram (Flyway V1–V25)

This diagram reflects all **28 tables** defined across Flyway `V1`–`V25`. Dashed/logical links (`..`) denote ID-only references without database foreign keys; solid lines denote enforced PostgreSQL foreign keys (including the legacy V3/V4/V6 cross-module FKs noted above).

```mermaid
erDiagram
    %% ===== USER & ACCESSIBILITY =====
    users {
        uuid id PK
        varchar username UK "lower(username) live"
        varchar email UK "exact live"
        varchar platform_role "USER | ADMIN"
        varchar status "ACTIVE | LOCKED"
        int auth_version "V10 session ver"
        timestamptz deleted_at
    }
    refresh_tokens {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        timestamptz expires_at
        timestamptz revoked_at
        varchar revoked_reason "V24"
    }
    password_reset_tokens {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        timestamptz expires_at
        timestamptz used_at
    }
    user_preferences {
        uuid user_id PK, FK
        int font_scale "80..150"
        varchar theme "LIGHT | DARK"
        boolean high_contrast
        int revision
    }

    users ||--o{ refresh_tokens : "has sessions"
    users ||--o{ password_reset_tokens : "requests reset"
    users ||--o| user_preferences : "display settings"

    %% ===== RBAC (SHARED) =====
    roles {
        varchar code PK
        varchar scope "PLATFORM | COURSE"
    }
    permissions {
        varchar code PK
        varchar scope "PLATFORM | COURSE"
    }
    role_permissions {
        varchar role_code PK, FK
        varchar permission_code PK, FK
    }

    roles ||--o{ role_permissions : "grants"
    permissions ||--o{ role_permissions : "granted to"

    %% ===== COURSE =====
    categories {
        uuid id PK
        varchar slug UK
        varchar status "PUBLIC | PRIVATE"
        uuid created_by FK
    }
    courses {
        uuid id PK
        uuid category_id FK
        uuid instructor_id FK
        varchar slug UK
        varchar status "DRAFT | PUBLISHED | HIDDEN"
        bigint version "V9 optimistic lock"
        boolean hidden_by_admin "V9"
    }
    sections {
        uuid id PK
        uuid course_id FK
        int position "UK(course_id, position)"
    }
    lessons {
        uuid id PK
        uuid id_section FK
        varchar content_type "VIDEO|TEXT|DOCUMENT|SLIDES"
        int position "UK(id_section, position)"
    }
    course_team_members {
        uuid id PK
        uuid course_id FK
        uuid user_id FK
        boolean can_grade
    }

    users ||--o{ categories : "creates"
    categories ||--o{ courses : "classifies"
    users ||--o{ courses : "owns"
    courses ||--o{ sections : "contains"
    sections ||--o{ lessons : "contains"
    courses ||--o{ course_team_members : "has TA"
    users ||--o{ course_team_members : "assists in"

    %% ===== LEARNING =====
    enrolments {
        uuid id PK
        uuid user_id FK
        uuid course_id FK
        varchar status "ACTIVE|COMPLETED|DROPPED"
        uuid last_lesson_id
        bigint version
    }
    lesson_progress {
        uuid id PK
        uuid enrolment_id FK
        uuid lesson_id FK
        int furthest_seconds
        int furthest_percent
        timestamptz completed_at
        bigint version
    }
    sync_operations {
        uuid user_id PK, FK
        uuid operation_id PK
        varchar type "SAVE_POSITION|COMPLETE_LESSON"
        varchar result "APPLIED|DUPLICATE|IGNORED|REJECTED"
        char payload_digest "V11 SHA-256"
        timestamptz processed_at
    }

    users ||--o{ enrolments : "enrols"
    courses ||--o{ enrolments : "has learners"
    enrolments ||--o{ lesson_progress : "tracks"
    lessons ||--o{ lesson_progress : "studied in"
    users ||--o{ sync_operations : "sync receipts"

    %% ===== ASSESSMENT =====
    assessments {
        uuid id PK
        uuid course_id "logical ref"
        uuid lesson_id "logical ref"
        varchar mode "PRACTICE | GRADED"
        varchar status "DRAFT | PUBLISHED"
        boolean grades_published "deprecated V23, unused"
        uuid created_by FK
        bigint version "V12"
    }
    assessment_questions {
        uuid id PK
        uuid assessment_id FK
        int question_order "V12 UK"
        varchar question_type "MULTIPLE_CHOICE | ESSAY"
        numeric points
    }
    assessment_attempts {
        uuid id PK
        uuid assessment_id FK
        uuid student_id FK
        varchar status "IN_PROGRESS|SUBMITTED|GRADED"
        boolean is_offline_sync
        uuid local_attempt_id "V13 partial UK"
        jsonb draft_answers "V22"
        int draft_revision "V22"
        boolean auto_submitted "V22"
        bigint version "V12"
    }
    attempt_answers {
        uuid id PK
        uuid attempt_id FK
        uuid question_id FK
        numeric earned_points "nullable for ESSAY"
    }

    courses ||..o{ assessments : "has quizzes"
    users ||--o{ assessments : "authors"
    assessments ||--o{ assessment_questions : "defines"
    assessments ||--o{ assessment_attempts : "attempted via"
    users ||--o{ assessment_attempts : "takes"
    assessment_attempts ||--o{ attempt_answers : "submits"
    assessment_questions ||--o{ attempt_answers : "answered by"

    %% ===== INTERACTION =====
    comments {
        uuid id PK
        uuid lesson_id "logical ref, V25"
        uuid course_id FK
        uuid author_id FK
        uuid parent_id FK
        varchar status "VISIBLE | REMOVED"
        bigint version
    }
    content_reports {
        uuid id PK
        uuid comment_id FK
        uuid reporter_id FK
        varchar status "OPEN|RESOLVED|DISMISSED"
        bigint version "V15"
    }
    course_announcements {
        uuid id PK
        uuid course_id FK
        uuid author_id FK
    }
    deadline_reminders {
        uuid id PK
        uuid course_id FK
        uuid created_by FK
        timestamptz due_at
        timestamptz claimed_at "V14"
        timestamptz reminded_at
    }
    notifications {
        uuid id PK
        uuid user_id FK
        varchar type
        varchar dedup_key "V14 partial UK"
        timestamptz read_at
    }
    notification_preferences {
        uuid user_id PK "V21 no FK"
        boolean deadline_reminders
        boolean course_announcements
        boolean email_enabled
    }

    lessons ||..o{ comments : "discussed in"
    comments ||--o{ comments : "1-level reply"
    comments ||--o{ content_reports : "reported via"
    courses ||--o{ course_announcements : "announces"
    courses ||--o{ deadline_reminders : "schedules"
    users ||--o{ notifications : "receives"
    users ||..o| notification_preferences : "configures"

    %% ===== ADMIN & SHARED INFRA =====
    audit_entries {
        uuid id PK
        uuid actor_id FK
        varchar action "V19 8 actions"
        varchar target_type "ACCOUNT|COURSE|REPORT|CATEGORY"
        uuid target_id
        timestamptz occurred_at
    }
    audit_entry_details {
        uuid audit_entry_id PK, FK
        varchar detail_key PK
        varchar detail_value
    }
    event_publication {
        uuid id PK
        text listener_id
        text event_type
        timestamptz completion_date
    }

    users ||--o{ audit_entries : "performs"
    audit_entries ||--o{ audit_entry_details : "has metadata"
```
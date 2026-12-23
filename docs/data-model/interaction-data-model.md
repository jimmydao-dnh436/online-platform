# Data Model — Interaction Module

> **Schema status.** The tables and the SQL in section 4 match Flyway V1–V25. V3 creates `comments`, `content_reports`, `notifications`, `course_announcements` and `deadline_reminders`; V7 creates `event_publication` (shared infrastructure); V14 adds `deadline_reminders.claimed_at`, `notifications.dedup_key` and two partial unique indexes; V15 adds `content_reports.version` and the open-report unique index; V21 creates `notification_preferences` and grants `discussion:moderate`; V25 drops the foreign key `fk_comments_lesson`. No other migration touches these tables.

Module: `interaction` · Tables: `comments`, `content_reports`, `course_announcements`, `notifications`, `deadline_reminders`, `notification_preferences` · Shared infrastructure: `event_publication` · Schema version V25

Derived from the Flyway migrations in `src/main/resources/db/migration`, the JPA entities in `interaction/entity`, the repositories in `interaction/repository` and the services in `interaction/service`. Anything that could not be confirmed from those files is marked "(Unverified)". No database was run to write this document.

The Interaction module stores lesson discussions (comments and replies), reports against comments, course announcements, in-app notifications, deadline reminders and per-user notification switches. Accounts, courses and lessons belong to other modules and are reached by id or through their public APIs. The Administration module does not own a table for reports: it decides them through the `ContentModeration` contract implemented by `ContentModerationService`, and stores only its own audit log (see [admin-data-model.md](admin-data-model.md)).

## 1. Ownership

| Table | Owner | Notes |
|---|---|---|
| `comments` | interaction | Written by `DiscussionService`, `CommentRemovalService` |
| `content_reports` | interaction | Created by `ReportService`; decided by `ContentModerationService`, which the admin module calls through the `ContentModeration` contract |
| `course_announcements` | interaction | Written by `AnnouncementService` |
| `notifications` | interaction | Written by `NotificationService`, `NotificationInserts`, `DeadlineReminderClaims`; read-state by `NotificationService` / `NotificationRepository` |
| `deadline_reminders` | interaction | Written by `DeadlineReminderService`, `DeadlineReminderRepository`, `DeadlineReminderClaims` |
| `notification_preferences` | interaction | Written by `NotificationPreferenceService` through `NotificationPreferenceRepository.upsert` |
| `event_publication` | shared (Spring Modulith) | Used by the listeners of interaction and admin; not mapped by an interaction entity |

Reports are owned by interaction. The admin module never reads or writes `content_reports` directly: it calls `findReports`, `findReport` and `resolve` and receives a `ContentReportView`. It records its own `audit_entries` row (target type `REPORT`) in its own transaction logic.

## 2. Cross-module rules and design notes

- Ids of other modules (`users`, `courses`, `lessons`) are plain UUID columns in the entities (no JPA association).
- **Foreign keys.** The V3 SQL does contain real foreign keys to other modules' tables: `comments.course_id -> courses`, `comments.author_id -> users`, `content_reports.reporter_id -> users`, `notifications.user_id -> users (ON DELETE CASCADE)`, `course_announcements.course_id -> courses`, `course_announcements.author_id -> users`, `deadline_reminders.course_id -> courses (ON DELETE CASCADE)`, `deadline_reminders.created_by -> users`. These differ from the project rule against cross-module foreign keys (CON-10). V21 follows the rule (`notification_preferences.user_id` has no foreign key), and V25 removed `comments.lesson_id -> lessons`: a lesson with comments can be deleted, its comment rows are kept, are no longer listed, and remain reachable for reports and moderation by comment id.
- `comments.removed_by` and `content_reports.resolved_by` have no foreign key.
- Within the module: `content_reports.comment_id -> comments (ON DELETE CASCADE)` and `comments.parent_id -> comments (ON DELETE CASCADE)`.
- Comments are soft-deleted (`status = 'REMOVED'`); the application never deletes a comment row, so the cascades only matter for manual cleanup.
- **Comment status.** The CHECK constraint and the `CommentStatus` enum allow only `VISIBLE` and `REMOVED`. There is no `HIDDEN` value in V1–V25. (Unverified: whether any ticket or contract expects a `HIDDEN` comment status; this is a conflict between that expectation and the schema, to be reported rather than assumed.) The "edited" marker is the boolean column `comments.edited`, set to TRUE by `CommentEntity.edit`.
- Timestamps are `TIMESTAMPTZ` (UTC instants); ids are UUIDs assigned by the application, not by the database.
- Replies have one level only: `parent_id` is NULL for a root comment and the root comment id for a reply. This is enforced in `DiscussionService.post`, not by the schema.

## 3. Tables

### comments

A comment or reply in a lesson discussion. Columns: `id` UUID PK; `lesson_id` UUID NOT NULL; `course_id` UUID NOT NULL; `author_id` UUID NOT NULL; `parent_id` UUID NULL; `content` TEXT NOT NULL; `status` VARCHAR(16) NOT NULL CHECK in (`VISIBLE`, `REMOVED`); `edited` BOOLEAN NOT NULL DEFAULT FALSE; `created_at`, `updated_at` TIMESTAMPTZ NOT NULL; `removed_at` TIMESTAMPTZ NULL; `removed_by` UUID NULL; `version` BIGINT NOT NULL DEFAULT 0 (JPA `@Version`).

Indexes: `idx_comments_lesson_created (lesson_id, created_at)`, `idx_comments_parent (parent_id)`, `idx_comments_author (author_id)`.

Writes: `DiscussionService.post` inserts with status `VISIBLE`, `edited = false` (a reply reads its root with `FOR SHARE`, so it cannot slip past a concurrent removal of the root); `edit` (author only, `requireWritableParticipant`) sets `content`, `updated_at`, `edited = true`; `delete` and `CommentRemovalService.remove` set `REMOVED`, `removed_at`, `removed_by`, `updated_at` (replies of a removed root are removed too). Removal is idempotent (a REMOVED comment is left unchanged). `ContentModerationService.resolve` removes a reported comment through `CommentRemovalService`. Optimistic locking uses `version`.

### content_reports

A learner's report against a comment. Columns: `id` UUID PK; `comment_id` UUID NOT NULL FK `comments` ON DELETE CASCADE; `reporter_id` UUID NOT NULL FK `users`; `reason` VARCHAR(1000) NOT NULL; `status` VARCHAR(16) NOT NULL CHECK in (`OPEN`, `RESOLVED`, `DISMISSED`); `created_at` TIMESTAMPTZ NOT NULL; `resolved_at` TIMESTAMPTZ NULL; `resolved_by` UUID NULL (no FK); `resolution_note` VARCHAR(500) NULL; `version` BIGINT NOT NULL DEFAULT 0 (V15, JPA `@Version`).

Indexes: `idx_content_reports_status_created (status, created_at)`, `idx_content_reports_comment (comment_id)`, `idx_content_reports_reporter (reporter_id)`, and the partial unique index `uq_content_reports_open (comment_id, reporter_id) WHERE status = 'OPEN'` (V15): at most one OPEN report per reporter and comment; a new report is allowed after the earlier one is RESOLVED or DISMISSED.

Writes: `ReportService.report` inserts an OPEN report (visible comment, participant, not the author; the unique index decides a race and is mapped to the "already reported" error). `ContentModerationService.resolve` sets `status` (RESOLVED when the content is removed, DISMISSED otherwise), `resolved_at`, `resolved_by`, `resolution_note`, and flushes inside a try block so the `version` check turns a concurrent decision into a "decided concurrently" error before the comment is removed or anyone is notified. V15 closed pre-existing duplicate OPEN reports as DISMISSED with `resolved_by` NULL and the note "Duplicate open report closed by migration V15".

### course_announcements

An announcement published to a course. Columns: `id` UUID PK; `course_id` UUID NOT NULL FK `courses`; `author_id` UUID NOT NULL FK `users`; `title` VARCHAR(200) NOT NULL; `content` TEXT NOT NULL; `created_at` TIMESTAMPTZ NOT NULL. Index: `idx_course_announcements_course_created (course_id, created_at)`. No `version` column; rows are only inserted (no update or delete path was found in `AnnouncementService`).

Writes: `AnnouncementService.publish` (course manager only) inserts the row and, in the same transaction, one `COURSE_ANNOUNCEMENT` notification per recipient who has not switched announcements off.

### notifications

An in-app notification of one user. Columns: `id` UUID PK; `user_id` UUID NOT NULL FK `users` ON DELETE CASCADE; `type` VARCHAR(32) NOT NULL CHECK in (`COMMENT_REPLY`, `COMMENT_REMOVED`, `REPORT_RESOLVED`, `COURSE_ANNOUNCEMENT`, `DEADLINE_REMINDER`, `COURSE_HIDDEN`, `ACCOUNT_STATUS`, `COURSE_COMPLETED`); `title` VARCHAR(200) NOT NULL; `message` VARCHAR(1000) NULL; `link` VARCHAR(500) NULL; `reference_id` UUID NULL; `created_at` TIMESTAMPTZ NOT NULL; `read_at` TIMESTAMPTZ NULL (NULL = unread); `dedup_key` VARCHAR(200) NULL (V14). The enum `NotificationType` matches the CHECK list.

Indexes: `idx_notifications_user_created (user_id, created_at)`, `idx_notifications_user_unread (user_id, read_at)`, and two partial unique indexes from V14:

- `uk_notifications_deadline_reminder (user_id, reference_id) WHERE type = 'DEADLINE_REMINDER'`: one reminder notification per recipient and reminder. V14 first deleted older duplicates (the oldest row of each group is kept).
- `uk_notifications_dedup_key (user_id, dedup_key) WHERE dedup_key IS NOT NULL`: replay protection for event-driven notifications; rows with a NULL key are never in conflict.

Writes:

| Writer | What it writes |
|---|---|
| `NotificationService` (`notifyCommentReply`, `notifyCommentRemoved`, `notifyReportResolved`) | JPA `save` of `COMMENT_REPLY`, `COMMENT_REMOVED`, `REPORT_RESOLVED`; `dedup_key` stays NULL |
| `NotificationService.notifyCourseAnnouncement` | `saveAll` of `COURSE_ANNOUNCEMENT` for recipients allowed by `notification_preferences` |
| `NotificationService.notifyDeadline` -> `DeadlineReminderClaims.insertNotifications` | Native batch `INSERT ... ON CONFLICT (user_id, reference_id) WHERE type = 'DEADLINE_REMINDER' DO NOTHING`; `reference_id` is the reminder id |
| `InteractionEventListener` -> `NotificationService.notifyCourseHidden/notifyAccountStatus/notifyCourseCompleted` -> `NotificationInserts.insertOnce` | Native `INSERT ... ON CONFLICT (user_id, dedup_key) WHERE dedup_key IS NOT NULL DO NOTHING`. Key format: `course-hidden:<courseId>:<occurredAt>`, `account-status:<userId>:<occurredAt>`, `course-completed:<enrolmentId>:<occurredAt>` |
| `NotificationRepository.markAllRead`, `NotificationService` (mark one read) | `read_at` only (conditional update where `read_at IS NULL` for mark-all) |

Titles and messages are truncated to the column lengths before insert. No `version` column; notifications are not updated except for `read_at`.

### deadline_reminders

A reminder created by a course manager for a due date. Columns: `id` UUID PK; `course_id` UUID NOT NULL FK `courses` ON DELETE CASCADE; `created_by` UUID NOT NULL FK `users`; `title` VARCHAR(200) NOT NULL; `due_at` TIMESTAMPTZ NOT NULL; `created_at` TIMESTAMPTZ NOT NULL; `reminded_at` TIMESTAMPTZ NULL ("all learners were notified" marker); `claimed_at` TIMESTAMPTZ NULL (V14, the moment a scan took the row). Index: `idx_deadline_reminders_due (reminded_at, due_at)`. No `version` column; concurrency is handled with guarded SQL instead.

Writes and locking:

- `DeadlineReminderService.create` inserts (`reminded_at` and `claimed_at` NULL). Creating or moving a reminder requires a course that is not hidden and a `due_at` later than now plus one scan interval (`app.interaction.deadline-scan-ms`, default one hour).
- `DeadlineReminderRepository.updateIfNotSent` and `deleteIfNotSent` are single native statements guarded by `reminded_at IS NULL`; 0 rows means missing or already sent (the service then looks the row up to choose the error).
- `DeadlineReminderClaims.claimDue` (hourly scan, own `REQUIRES_NEW` transaction): `WITH due AS MATERIALIZED (SELECT id ... WHERE reminded_at IS NULL AND due_at BETWEEN now AND now + window AND (claimed_at IS NULL OR claimed_at < staleBefore) ORDER BY due_at LIMIT ? FOR UPDATE SKIP LOCKED) UPDATE deadline_reminders SET claimed_at = ? FROM due ... RETURNING id, course_id, title, due_at`. `MATERIALIZED` picks the rows once, so a claim never exceeds the limit. Concurrent instances get disjoint rows; a claim older than the stale limit with `reminded_at` NULL is a crashed worker and is taken again.
- `DeadlineReminderClaims.markReminded`: `UPDATE ... SET reminded_at = ? WHERE id = ? AND reminded_at IS NULL`; returns false if already marked. It runs in the same per-reminder `REQUIRES_NEW` transaction as the notification inserts.
- Delivery reads and locks the row again (`lockUnsent`) and sends nothing when it was deleted, moved out of the window or belongs to a hidden course. The window is 24 hours, a claim is stale after 15 minutes and a batch holds 50 rows (`DeadlineReminderService`).

### notification_preferences

Per-user switches (V21, FR-INT-10). Columns: `user_id` UUID PK (no foreign key); `deadline_reminders` BOOLEAN NOT NULL DEFAULT TRUE; `course_announcements` BOOLEAN NOT NULL DEFAULT TRUE; `email_enabled` BOOLEAN NOT NULL DEFAULT FALSE; `updated_at` TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP. No other indexes, no `version` column.

A user without a row has the defaults, so a read never inserts. `NotificationPreferenceRepository.upsert` writes with one atomic `INSERT ... ON CONFLICT (user_id) DO UPDATE`: a NULL argument keeps the stored value (or takes the default for a new row), so two first PATCH requests cannot collide on the primary key. `NotificationPreferenceGate` reads the rows to filter recipients and decide who also gets an email after commit.

### event_publication (shared infrastructure, V7)

Registry of Spring Modulith (`spring-modulith-starter-jpa`). Not an interaction business table. Columns: `id` UUID PK; `listener_id` TEXT NOT NULL; `event_type` TEXT NOT NULL; `serialized_event` TEXT NOT NULL; `publication_date` TIMESTAMPTZ NOT NULL; `completion_date` TIMESTAMPTZ NULL; `status` VARCHAR(32) NULL (stored by enum name, no CHECK); `completion_attempts` INTEGER NOT NULL DEFAULT 0; `last_resubmission_date` TIMESTAMPTZ NULL. Indexes: `idx_event_publication_serialized_event` (HASH on `serialized_event`) and `idx_event_publication_completion_date (completion_date)`. The archive table of the "archive" completion mode is not created.

Use: each `@ApplicationModuleListener` event is stored in the publisher's transaction and marked complete when the listener returns. Listeners of interaction (`InteractionEventListener`: `AdminEvents.CourseHiddenByAdmin`, `AdminEvents.AccountStatusChanged`, `LearningEvents.CourseCompleted`) and of admin (`AuditEventListener`) use it. Delivery is at-least-once, which is why interaction notifications carry a `dedup_key`. `EventPublicationMaintenance` (property `app.events.maintenance-enabled`, default true) resubmits incomplete publications older than `app.events.resubmit-older-than` (default 5 minutes, run every 5 minutes) and deletes completed ones older than `app.events.completed-retention` (default 7 days, run hourly).

## 4. Invariants summary

| Invariant | Enforced by |
|---|---|
| Comment status is VISIBLE or REMOVED | CHECK `comments.status` |
| A removed comment is not edited, replied to or reported | `DiscussionService.requireVisible`, `ReportService` (application) |
| One OPEN report per (comment, reporter) | `uq_content_reports_open` |
| A report is decided once | status check in `resolve` plus `version` |
| One DEADLINE_REMINDER notification per (user, reminder) | `uk_notifications_deadline_reminder` |
| One event-driven notification per (user, dedup key) | `uk_notifications_dedup_key` |
| A reminder that was sent is not edited or deleted | `reminded_at IS NULL` guard in the statements |
| Preference defaults apply without a row | column defaults and `upsert` COALESCE |

## 5. Permissions

V21 inserts the permission `discussion:moderate` (scope `COURSE`) into `permissions` and grants it to the roles `COURSE_ADMIN` and `INSTRUCTOR` in `role_permissions`. Those two tables belong to the account module (created in V8); interaction only relies on the grant so that a teaching assistant can remove comments without `course:update`.

## 6. Database schema

```sql
-- Interaction module. State after Flyway V1..V25.
-- V3 created the first five tables; V14, V15 added columns and indexes; V21 created notification_preferences;
-- V25 dropped the foreign key from comments to lessons.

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
    CONSTRAINT fk_comments_course FOREIGN KEY (course_id) REFERENCES courses (id),
    CONSTRAINT fk_comments_user   FOREIGN KEY (author_id) REFERENCES users (id),
    CONSTRAINT fk_comments_parent FOREIGN KEY (parent_id) REFERENCES comments (id) ON DELETE CASCADE
);
CREATE INDEX idx_comments_lesson_created ON comments (lesson_id, created_at);
CREATE INDEX idx_comments_parent         ON comments (parent_id);
CREATE INDEX idx_comments_author         ON comments (author_id);

CREATE TABLE content_reports (
    id              UUID          PRIMARY KEY,
    comment_id      UUID          NOT NULL REFERENCES comments (id) ON DELETE CASCADE,
    reporter_id     UUID          NOT NULL REFERENCES users (id),
    reason          VARCHAR(1000) NOT NULL,
    status          VARCHAR(16)   NOT NULL CHECK (status IN ('OPEN', 'RESOLVED', 'DISMISSED')),
    created_at      TIMESTAMPTZ   NOT NULL,
    resolved_at     TIMESTAMPTZ,
    resolved_by     UUID,
    resolution_note VARCHAR(500),
    version         BIGINT        NOT NULL DEFAULT 0                -- V15
);
CREATE INDEX idx_content_reports_status_created ON content_reports (status, created_at);
CREATE INDEX idx_content_reports_comment        ON content_reports (comment_id);
CREATE INDEX idx_content_reports_reporter       ON content_reports (reporter_id);
CREATE UNIQUE INDEX uq_content_reports_open                          -- V15
    ON content_reports (comment_id, reporter_id) WHERE status = 'OPEN';

CREATE TABLE notifications (
    id           UUID         PRIMARY KEY,
    user_id      UUID         NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type         VARCHAR(32)  NOT NULL CHECK (type IN ('COMMENT_REPLY', 'COMMENT_REMOVED', 'REPORT_RESOLVED',
                              'COURSE_ANNOUNCEMENT', 'DEADLINE_REMINDER', 'COURSE_HIDDEN', 'ACCOUNT_STATUS',
                              'COURSE_COMPLETED')),
    title        VARCHAR(200) NOT NULL,
    message      VARCHAR(1000),
    link         VARCHAR(500),
    reference_id UUID,
    created_at   TIMESTAMPTZ  NOT NULL,
    read_at      TIMESTAMPTZ,
    dedup_key    VARCHAR(200)                                        -- V14
);
CREATE INDEX idx_notifications_user_created ON notifications (user_id, created_at);
CREATE INDEX idx_notifications_user_unread  ON notifications (user_id, read_at);
CREATE UNIQUE INDEX uk_notifications_deadline_reminder               -- V14
    ON notifications (user_id, reference_id) WHERE type = 'DEADLINE_REMINDER';
CREATE UNIQUE INDEX uk_notifications_dedup_key                       -- V14
    ON notifications (user_id, dedup_key) WHERE dedup_key IS NOT NULL;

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
    reminded_at TIMESTAMPTZ,
    claimed_at  TIMESTAMPTZ                                          -- V14
);
CREATE INDEX idx_deadline_reminders_due ON deadline_reminders (reminded_at, due_at);

-- V21: no foreign key to users on purpose.
CREATE TABLE notification_preferences (
    user_id              UUID        PRIMARY KEY,
    deadline_reminders   BOOLEAN     NOT NULL DEFAULT TRUE,
    course_announcements BOOLEAN     NOT NULL DEFAULT TRUE,
    email_enabled        BOOLEAN     NOT NULL DEFAULT FALSE,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- V21 permission grant (tables owned by the account module)
INSERT INTO permissions (code, scope) VALUES ('discussion:moderate', 'COURSE');
INSERT INTO role_permissions (role_code, permission_code) VALUES
    ('COURSE_ADMIN', 'discussion:moderate'),
    ('INSTRUCTOR',   'discussion:moderate');

-- V7: Spring Modulith event registry (shared infrastructure)
CREATE TABLE event_publication (
    id                     UUID        PRIMARY KEY,
    listener_id            TEXT        NOT NULL,
    event_type             TEXT        NOT NULL,
    serialized_event       TEXT        NOT NULL,
    publication_date       TIMESTAMPTZ NOT NULL,
    completion_date        TIMESTAMPTZ,
    status                 VARCHAR(32),
    completion_attempts    INTEGER     NOT NULL DEFAULT 0,
    last_resubmission_date TIMESTAMPTZ
);
CREATE INDEX idx_event_publication_serialized_event ON event_publication USING HASH (serialized_event);
CREATE INDEX idx_event_publication_completion_date  ON event_publication (completion_date);
```

## 7. Unverified points

- Whether a `HIDDEN` comment status is expected anywhere: the schema, the enum and the services only know `VISIBLE` and `REMOVED`.
- Whether `NotificationService` marks one notification read through JPA or a query (only `markAllRead` was read).
- The fields of `course_announcements` and `deadline_reminders` entities were not compared line by line with the SQL; the SQL above is taken from the migrations.
- Row-level behaviour (cascades, partial-index conflicts, `SKIP LOCKED`) was not run against PostgreSQL.

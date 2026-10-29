# Interaction API — Discussions, Moderation and Notifications

Module: `interaction` · Base paths: `/api/v1` · Version: 1.0

Use cases: [docs/use-cases/interaction-use-cases.md](../use-cases/interaction-use-cases.md) — UC-INT-01 to
UC-INT-05: post comments and replies, view a discussion, edit/delete own comments, remove a comment as course
team, report content, read notifications, set notification preferences, publish announcements and remind
learners about deadlines.

## 1. Functional requirements covered

| FR | Requirement | Where |
|---|---|---|
| FR-INT-01 | Post a comment in a lesson discussion | `POST /lessons/{lessonId}/discussion` |
| FR-INT-02 | Reply to a comment | `POST /lessons/{lessonId}/discussion` with `parentCommentId` |
| FR-INT-03 | View the discussion of a lesson | `GET /lessons/{lessonId}/discussion` |
| FR-INT-04 | Edit or delete an own comment | `PATCH /comments/{commentId}`, `DELETE /comments/{commentId}` |
| FR-INT-05 | Remove any comment as the course team or an administrator | `DELETE /comments/{commentId}` |
| FR-INT-06 | Report inappropriate content | `POST /comments/{commentId}/reports`; administrators resolve through `/api/v1/admin/reports` |
| FR-INT-07 | Receive in-app notifications | Created automatically (`COMMENT_REPLY`, `COMMENT_REMOVED`, `REPORT_RESOLVED`, `COURSE_ANNOUNCEMENT`, `DEADLINE_REMINDER`, `COURSE_HIDDEN`, `ACCOUNT_STATUS`, `COURSE_COMPLETED`) |
| FR-INT-08 | List notifications and manage the read state | `GET /notifications`, `GET /notifications/unread-count`, `PATCH /notifications/{id}/read`, `POST /notifications/read-all` |
| FR-INT-09 | Remind learners of an approaching deadline | `POST /instructor/courses/{courseId}/deadline-reminders` plus an hourly scan |
| FR-INT-10 | Choose notification preferences | `GET` / `PATCH /notification-preferences` |
| FR-INT-11 | Publish course announcements | `POST /instructor/courses/{courseId}/announcements`, `GET /courses/{courseId}/announcements` |
| FR-INT-12 | Email notifications | `EmailNotifier` channel; the default adapter logs the message instead of sending mail |

## 2. Rules applied by this API

| Rule | Source | Applied as |
|---|---|---|
| Only enrolled learners and the course team join a discussion | BR-INT-01 | otherwise 403 `DISCUSSION_FORBIDDEN`; an administrator may inspect any discussion |
| Replies have one level only | UC-INT-01 | `parentCommentId` must be a visible root comment of the same lesson, else 400 `VALIDATION_ERROR` |
| Only the author edits a comment | FR-INT-04 | otherwise 403 `COMMENT_FORBIDDEN` |
| The author or the course team/administrator deletes a comment | FR-INT-04, FR-INT-05 | soft delete: `status=REMOVED`; deleting a root comment also hides its replies |
| A user cannot report their own comment | FR-INT-06 | 400 `CANNOT_REPORT_OWN_COMMENT` |
| The same user cannot open two reports for one comment | FR-INT-06 | 409 `ALREADY_REPORTED` |
| `REMOVE_CONTENT` resolves the report and removes the comment; `DISMISS` keeps it | BR-INT-02 | handled by `shared.contract.ContentModeration`, used by `/api/v1/admin/reports` |
| Notifications respect the user's preferences | FR-INT-10 | in-app and email channels can be switched off; deadlines and announcements have their own switches |
| Deadlines are reminded once, when due within 24 hours | FR-INT-09 | hourly scheduled scan (`app.interaction.deadline-scan-ms`, default 3 600 000 ms) |

## 3. Conventions

Same as the other APIs:

- `application/json; charset=utf-8`; timestamps ISO-8601 UTC (`2026-10-29T10:15:30Z`); identifiers are UUIDs.
- `Authorization: Bearer <accessToken>` on every endpoint.
- Lists are paged: `page` (from 0, default 0) and `size` (default 20, at most 50). Response:
  `{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }`.
- Errors use RFC 9457 Problem Details with a machine-readable `code`.

### Error codes

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Invalid body or parameter; `errors` names the fields |
| 400 | `CANNOT_REPORT_OWN_COMMENT` | The reporter wrote the comment |
| 403 | `DISCUSSION_FORBIDDEN` | The caller is neither enrolled nor in the course team (and not an administrator) |
| 403 | `COMMENT_FORBIDDEN` | The caller is not the author (edit) or neither the author nor a moderator (delete) |
| 403 | `NOT_COURSE_TEAM` | Announcement or deadline created by someone outside the course team |
| 404 | `LESSON_NOT_FOUND` | Unknown lesson id |
| 404 | `COURSE_NOT_FOUND` | Unknown course id |
| 404 | `COMMENT_NOT_FOUND` | Unknown or removed comment |
| 404 | `NOTIFICATION_NOT_FOUND` | Unknown notification, or one belonging to another user |
| 404 | `REPORT_NOT_FOUND` | Unknown report (administrator API) |
| 409 | `ALREADY_REPORTED` | An open report by the same user already exists for this comment |
| 409 | `REPORT_ALREADY_RESOLVED` | The report was already resolved or dismissed |
| 409 | `CONCURRENT_UPDATE` | The same data changed by another request; retry |

## 4. Discussion

### 4.1 `GET /api/v1/lessons/{lessonId}/discussion`

Visible root comments, oldest first, each with its replies (oldest first). Paged by root comment.

```json
{
  "content": [
    {
      "id": "3f6c2a1e-8b5d-4c7a-9e21-5a4b3c2d1e0f",
      "lessonId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
      "parentId": null,
      "authorId": "7a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d",
      "content": "Could you explain the second example?",
      "edited": false,
      "createdAt": "2026-10-29T09:00:00Z",
      "updatedAt": "2026-10-29T09:00:00Z",
      "replies": [
        {
          "id": "1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e",
          "lessonId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
          "parentId": "3f6c2a1e-8b5d-4c7a-9e21-5a4b3c2d1e0f",
          "authorId": "8b9c0d1e-2f3a-4b5c-8d6e-7f8a9b0c1d2e",
          "content": "Sure, see minute 4.",
          "edited": false,
          "createdAt": "2026-10-29T09:05:00Z",
          "updatedAt": "2026-10-29T09:05:00Z",
          "replies": []
        }
      ]
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

Removed comments and their replies are not returned.

### 4.2 `POST /api/v1/lessons/{lessonId}/discussion`

Body:

```json
{ "content": "Could you explain the second example?", "parentCommentId": null }
```

`parentCommentId` is omitted (`null`) for a root comment and set to a root comment id for a reply.
Response `201 Created` with the created `CommentResponse` (same shape as above, `replies` empty).

## 5. Edit and delete comments

### 5.1 `PATCH /api/v1/comments/{commentId}`

The author edits their own visible comment.

```json
{ "content": "Updated question" }
```

Response `200 OK`: the comment with `edited=true` and a new `updatedAt`.

### 5.2 `DELETE /api/v1/comments/{commentId}`

The author (FR-INT-04) or a course-team member/administrator (FR-INT-05) deletes the comment.
Response `204 No Content`. The row is kept with `status=REMOVED` so reports still show an excerpt;
removing a root comment also removes its visible replies. The author is notified when a moderator
removes their comment.

## 6. Report content

### 6.1 `POST /api/v1/comments/{commentId}/reports`

```json
{ "reason": "Insulting other learners" }
```

Response `201 Created`:

```json
{
  "id": "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f",
  "commentId": "3f6c2a1e-8b5d-4c7a-9e21-5a4b3c2d1e0f",
  "reason": "Insulting other learners",
  "status": "OPEN",
  "createdAt": "2026-10-29T10:15:30Z"
}
```

### 6.2 Administrator side

The module implements `shared.contract.ContentModeration`, so the existing administrator endpoints
([docs/api/admin-api.md](admin-api.md)) work without changes:

| Endpoint | Effect |
|---|---|
| `GET /api/v1/admin/reports?status=OPEN` | Lists reports; the excerpt and ids come from this module |
| `GET /api/v1/admin/reports/{reportId}` | One report |
| `POST /api/v1/admin/reports/{reportId}/resolution` | `REMOVE_CONTENT` → comment removed, report `RESOLVED`; `DISMISS` → comment stays, report `DISMISSED` |

The reporter receives a `REPORT_RESOLVED` notification when the report is handled.

## 7. Notifications

### 7.1 `GET /api/v1/notifications?unreadOnly=false&page=0&size=20`

Newest first. `unreadOnly=true` returns only unread notifications.

```json
{
  "content": [
    {
      "id": "d2e3f4a5-b6c7-4d8e-9f0a-1b2c3d4e5f6a",
      "type": "COMMENT_REPLY",
      "title": "New reply to your comment",
      "message": "Sure, see minute 4.",
      "link": "/courses/9a8b.../lessons/7c6d.../discussion",
      "referenceId": "1b2c3d4e-5f6a-4b7c-8d9e-0f1a2b3c4d5e",
      "createdAt": "2026-10-29T09:05:00Z",
      "readAt": null
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

### 7.2 Read state

| Endpoint | Effect |
|---|---|
| `GET /api/v1/notifications/unread-count` | `{ "count": 4 }` for the badge |
| `PATCH /api/v1/notifications/{notificationId}/read` | Marks one own notification as read; returns it (idempotent) |
| `POST /api/v1/notifications/read-all` | Marks every unread notification as read; returns `{ "count": <changed rows> }` |

A notification can only be read by its owner; anything else is 404 `NOTIFICATION_NOT_FOUND`.

### 7.3 `GET /api/v1/notification-preferences`

```json
{ "inApp": true, "email": true, "deadlineReminders": true, "courseAnnouncements": true }
```

A user without a saved row receives these defaults.

### 7.4 `PATCH /api/v1/notification-preferences`

Send only the fields that change; `null`/absent fields keep their current value.

```json
{ "email": false }
```

Response `200 OK`: the complete preference object.

## 8. Announcements (FR-INT-11)

### 8.1 `POST /api/v1/instructor/courses/{courseId}/announcements`

Course team only.

```json
{ "title": "Midterm room changed", "content": "The exam moves to room B2." }
```

Response `201 Created` with the announcement. Every learner with an `ACTIVE` or `COMPLETED`
enrolment receives a `COURSE_ANNOUNCEMENT` notification (in-app and/or email according to their
preferences).

### 8.2 `GET /api/v1/courses/{courseId}/announcements`

Enrolled learners, the course team and administrators; newest first, paged.

```json
{
  "content": [
    {
      "id": "e3f4a5b6-c7d8-4e9f-8a0b-1c2d3e4f5a6b",
      "courseId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
      "authorId": "7a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d",
      "title": "Midterm room changed",
      "content": "The exam moves to room B2.",
      "createdAt": "2026-10-29T10:15:30Z"
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

## 9. Deadline reminders (FR-INT-09)

### 9.1 `POST /api/v1/instructor/courses/{courseId}/deadline-reminders`

Course team only; `dueAt` must be in the future.

```json
{ "title": "Assignment 3", "dueAt": "2026-11-05T23:59:00Z" }
```

Response `201 Created`:

```json
{
  "id": "f4a5b6c7-d8e9-4f0a-8b1c-2d3e4f5a6b7c",
  "courseId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
  "title": "Assignment 3",
  "dueAt": "2026-11-05T23:59:00Z",
  "createdAt": "2026-10-29T10:15:30Z",
  "remindedAt": null
}
```

An hourly job looks for deadlines due within 24 hours that have not been reminded yet, sends a
`DEADLINE_REMINDER` to every enrolled learner and sets `remindedAt`. The interval is configurable:

| Property | Default | Meaning |
|---|---|---|
| `app.interaction.deadline-scan-ms` | `3600000` | Delay between scans (1 hour) |
| `app.interaction.deadline-initial-delay-ms` | `60000` | Delay before the first scan |

## 10. Email notifications (FR-INT-12)

Every notification offered on the email channel is passed to `interaction.service.EmailNotifier`.
Because the auth module does not expose email addresses yet, the default `LoggingEmailNotifier`
writes the recipient id, subject and body to the log. Replacing that bean with a real mail adapter
(for example Spring Mail backed by an address lookup) switches the channel on without changing the
business services.

## 11. Events consumed

`InteractionEventListener` reacts with `@ApplicationModuleListener`:

| Event | Notification |
|---|---|
| `AdminEvents.CourseHiddenByAdmin` | `COURSE_HIDDEN` to the course owner (BR-INT-03) |
| `AdminEvents.AccountStatusChanged` | `ACCOUNT_STATUS` to the user |
| `LearningEvents.CourseCompleted` | `COURSE_COMPLETED` to the learner |

## 12. Schema

Migration `db/migration/V20261029_1__interaction.sql` creates:

| Table | Purpose |
|---|---|
| `comments` | Root comments and one-level replies; `status` `VISIBLE`/`REMOVED` marks a soft delete |
| `content_reports` | Reports with `OPEN`, `RESOLVED`, `DISMISSED` and the resolution note |
| `notifications` | One row per in-app notification and user |
| `notification_preferences` | Per-user channel switches; no row means all channels on |
| `course_announcements` | Announcements of a course |
| `deadline_reminders` | Deadlines plus `reminded_at` so the scan notifies once |

Courses, lessons and users are referenced by UUID without a cross-module foreign key (CON-10).

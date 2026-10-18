# Learning API — Enrolment, Study, Progress and Offline Sync

Module: `learning` · Base path: `/api/v1/learning` · Version: 0.2 · Owners: Nhân, Phúc

Use cases: UC-LRN-01 to UC-LRN-06, UC-OFF-04, UC-OFF-06 — see
[docs/use-cases/learning-use-cases.md](../use-cases/learning-use-cases.md).

## 1. Overview

The module lets a user enrol in a published course, study its lessons in the instructor's order, save the
position, complete lessons and follow the progress. It is also the server side of the offline mode (Direction 7):
operations recorded on the device while offline are sent to `/sync` and applied exactly once.

### Who may call what

The platform role comes from the access token (auth-api.md, section 2). Learner and Instructor are roles **inside
a course**, decided per request:

| Caller | May use |
|---|---|
| Any logged-in user with platform role `USER` | Enrol (endpoint 1) in a course whose team they are not in |
| A user enrolled in the course (Active or Completed) | Endpoints 3, 5 to 10 for that course, and 11 |
| A user who left the course (Dropped) | Endpoint 1 only (to enrol again) |
| A member of the course team (owner, instructor, teaching assistant) | Endpoint 12 for that course |
| `ADMIN` | Nothing here: Administrator accounts do not study (SRS 3.4) |

## 2. Rules applied by this API

| Rule | Source | Applied as |
|---|---|---|
| Only Published courses can be enrolled in | BR-CRS-01, US-08 | 409 `COURSE_NOT_PUBLISHED` |
| Leaving keeps the progress; enrolling again restores it | OQ-05 | enrolment status `DROPPED`, then `ACTIVE` again |
| Lessons are shown in order, not locked | OQ-02 default | lesson state never `LOCKED` unless `app.learning.sequential-unlock=true` |
| Progress = completed lessons / lessons of the course, rounded down; 0 % for no lesson | BR-LRN-01 | `percent` field |
| A video is completed automatically at 90 % watched; a document at 90 % read | BR-LRN-02 | `app.learning.completion-threshold-percent=90` |
| A course is completed when every lesson is completed | FR-LRN-10 | enrolment status `COMPLETED` |
| A hidden course can still be studied by enrolled learners | OQ-04 default | no visibility check after enrolment |
| Offline: the furthest position wins; a completed lesson stays completed | BR-OFF-02 | `/sync` |
| Device times only order operations | BR-OFF-04 | times in the future are replaced by the server time |
| An offline operation takes effect at most once | FR-OFF-12 | `operationId` stored in `sync_operations` |

## 3. Conventions

Same as auth-api.md, section 3:

- `application/json; charset=utf-8`; timestamps ISO-8601 UTC (`2026-10-18T10:15:30Z`); identifiers are UUIDs.
- `Authorization: Bearer <accessToken>` on every endpoint. Missing or invalid token: 401 with an empty body.
- Lists are paged: `page` (from 0, default 0) and `size` (default 20, at most 50). Response:
  `{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }`.
- Errors use RFC 9457 Problem Details with a machine-readable `code`; validation errors add an `errors` map.

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "You are already enrolled in this course",
  "instance": "/api/v1/learning/courses/4b6e.../enrolment",
  "code": "ALREADY_ENROLLED"
}
```

### Error codes

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Body or parameter invalid; `errors` names the fields |
| 400 | `SYNC_BATCH_TOO_LARGE` | More than 100 operations in one `/sync` request |
| 401 | *(empty body)* | Missing, invalid or expired access token |
| 403 | `ENROLMENT_FORBIDDEN` | An Administrator, or a member of the course team, tries to enrol |
| 403 | `NOT_ENROLLED` | Study endpoint called without an Active or Completed enrolment (FR-LRN-11) |
| 403 | `LESSON_LOCKED` | Only when locking is on: an earlier lesson is not completed; body has `nextRequiredLessonId` |
| 403 | `NOT_COURSE_TEAM` | Endpoint 12 called by someone outside the course team |
| 404 | `COURSE_NOT_FOUND` | The course id does not exist |
| 404 | `LESSON_NOT_FOUND` | The lesson is not in this course (or was removed) |
| 404 | `ENROLMENT_NOT_FOUND` | The caller is not enrolled (endpoints 2 and 3) |
| 409 | `COURSE_NOT_PUBLISHED` | The course is Draft, Hidden or Archived |
| 409 | `ALREADY_ENROLLED` | The caller is already enrolled (Active or Completed) |
| 409 | `ENROLMENT_COMPLETED` | Leaving a completed course |
| 409 | `CONCURRENT_UPDATE` | The same data was changed by another request at the same moment; retry |
| 422 | `COMPLETION_THRESHOLD_NOT_MET` | A video is marked completed before 90 % was watched |

## 4. Endpoint summary

| # | Method | Path | Use case | Status | Description |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/learning/courses/{courseId}/enrolment` | UC-LRN-01 | v0.2 | Enrol (201) or enrol again (200) |
| 2 | DELETE | `/api/v1/learning/courses/{courseId}/enrolment` | UC-LRN-01 | v0.2 | Leave the course |
| 3 | GET | `/api/v1/learning/courses/{courseId}/enrolment` | UC-LRN-01 | v0.2 | My enrolment in this course (404 = not enrolled) |
| 4 | GET | `/api/v1/learning/my-courses` | UC-LRN-02 | v0.2 | My Courses: in progress or completed |
| 5 | GET | `/api/v1/learning/courses/{courseId}/outline` | UC-LRN-03 | v0.2 | Chapters and lessons with my state |
| 6 | GET | `/api/v1/learning/courses/{courseId}/lessons/{lessonId}` | UC-LRN-03 | v0.2 | Open a lesson: saved position, previous and next |
| 7 | PUT | `/api/v1/learning/courses/{courseId}/lessons/{lessonId}/position` | UC-LRN-04 | v0.2 | Save the position |
| 8 | POST | `/api/v1/learning/courses/{courseId}/lessons/{lessonId}/complete` | UC-LRN-05 | v0.2 | Mark the lesson completed |
| 9 | GET | `/api/v1/learning/courses/{courseId}/resume` | UC-LRN-04 | v0.2 | Where Continue goes |
| 10 | GET | `/api/v1/learning/courses/{courseId}/progress` | UC-LRN-05 | v0.2 | Course progress |
| 11 | POST | `/api/v1/learning/sync` | UC-OFF-06 | v0.2 | Send the offline queue |
| 12 | GET | `/api/v1/learning/courses/{courseId}/learners` | UC-LRN-06 | v0.2 (Could) | Learners and their progress, for the course team |

The lesson materials themselves (video URL, document file) are served by the Course module.

## 5. Endpoint details

### 5.1 `POST /api/v1/learning/courses/{courseId}/enrolment`

No body. Enrols the caller (FR-LRN-01).

Response `201 Created` (new enrolment) or `200 OK` (the caller had left and comes back; progress restored):

```json
{
  "id": "0b7c2f8e-5d43-4a52-9a0f-7c1e9d2b6a11",
  "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b",
  "status": "ACTIVE",
  "progressPercent": 0,
  "completedLessons": 0,
  "totalLessons": 18,
  "enrolledAt": "2026-10-18T10:15:30Z",
  "completedAt": null,
  "lastLessonId": null,
  "lastAccessedAt": null
}
```

Errors: `403 ENROLMENT_FORBIDDEN`, `404 COURSE_NOT_FOUND`, `409 COURSE_NOT_PUBLISHED`, `409 ALREADY_ENROLLED`.

### 5.2 `DELETE /api/v1/learning/courses/{courseId}/enrolment`

Leaves the course (FR-LRN-02). The progress is kept. Response `204 No Content`.

Errors: `404 ENROLMENT_NOT_FOUND`, `409 ENROLMENT_COMPLETED`.

### 5.3 `GET /api/v1/learning/courses/{courseId}/enrolment`

The caller's enrolment, same body as 5.1. Used by the course detail page to show Enrol or Continue.
Errors: `404 ENROLMENT_NOT_FOUND` (never enrolled, or left).

### 5.4 `GET /api/v1/learning/my-courses?status=ACTIVE&page=0&size=20`

| Parameter | Values | Default |
|---|---|---|
| `status` | `ACTIVE` (tab In progress) or `COMPLETED` (tab Completed) | `ACTIVE` |
| `page`, `size` | paging | 0, 20 (max 50) |

Sorted by the time the course was last studied, newest first (never studied: by enrolment time).

```json
{
  "content": [
    {
      "enrolmentId": "0b7c2f8e-5d43-4a52-9a0f-7c1e9d2b6a11",
      "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b",
      "courseTitle": "Java Spring Boot for Beginners",
      "thumbnailUrl": "https://storage.example/courses/4b6e/cover.webp",
      "ownerName": "Nguyen Van A",
      "status": "ACTIVE",
      "progressPercent": 33,
      "lastLessonId": "9d1e2f3a-4b5c-4d6e-8f9a-0b1c2d3e4f5a",
      "lastLessonTitle": "REST controllers",
      "lastAccessedAt": "2026-10-18T09:58:02Z"
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

Errors: `400 VALIDATION_ERROR` (`status=DROPPED`).

### 5.5 `GET /api/v1/learning/courses/{courseId}/outline`

```json
{
  "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b",
  "courseTitle": "Java Spring Boot for Beginners",
  "progress": { "courseId": "4b6e1f0a-...", "percent": 33, "completedLessons": 6, "totalLessons": 18, "status": "ACTIVE" },
  "chapters": [
    {
      "chapterId": "1a2b3c4d-...",
      "title": "Getting started",
      "position": 1,
      "completedLessons": 1,
      "totalLessons": 3,
      "lessons": [
        { "lessonId": "aa11...", "title": "Project setup", "type": "VIDEO", "position": 1, "durationSeconds": 540, "state": "COMPLETED" },
        { "lessonId": "bb22...", "title": "REST controllers", "type": "TEXT", "position": 2, "durationSeconds": null, "state": "IN_PROGRESS" },
        { "lessonId": "cc33...", "title": "Validation", "type": "DOCUMENT", "position": 3, "durationSeconds": null, "state": "NOT_STARTED" }
      ]
    }
  ]
}
```

`state`: `COMPLETED`, `IN_PROGRESS`, `NOT_STARTED`, or `LOCKED` (only when locking is on).
Errors: `403 NOT_ENROLLED`.

### 5.6 `GET /api/v1/learning/courses/{courseId}/lessons/{lessonId}`

Read-only. Returns what the lesson page needs from this module; the player then saves position 0 (endpoint 7).

```json
{
  "courseId": "4b6e...", "lessonId": "bb22...", "title": "REST controllers", "type": "TEXT",
  "durationSeconds": null, "state": "IN_PROGRESS",
  "positionSeconds": null, "positionPercent": 60,
  "previousLessonId": "aa11...", "nextLessonId": "cc33..."
}
```

Errors: `403 NOT_ENROLLED`, `403 LESSON_LOCKED` (`nextRequiredLessonId` in the body), `404 LESSON_NOT_FOUND`.

### 5.7 `PUT /api/v1/learning/courses/{courseId}/lessons/{lessonId}/position`

Call when the lesson opens (position 0), every 15 seconds while studying, on pause and when leaving the lesson.

Request:

```json
{ "positionSeconds": 312, "positionPercent": null, "recordedAt": "2026-10-18T10:20:00Z" }
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `positionSeconds` | integer | one of the two | ≥ 0; for videos; values beyond the video length are cut to the length |
| `positionPercent` | integer | one of the two | 0–100; for documents (share of pages read) and text (scroll) |
| `recordedAt` | timestamp | no | When the learner was at that position; server time if missing or in the future |

Response `200 OK`:

```json
{
  "lessonId": "aa11...", "state": "IN_PROGRESS",
  "positionSeconds": 312, "positionPercent": null, "completedAt": null,
  "applied": true,
  "courseProgress": { "courseId": "4b6e...", "percent": 33, "completedLessons": 6, "totalLessons": 18, "status": "ACTIVE" }
}
```

- The newest position by `recordedAt` is kept. `applied: false` means the request was older than the stored
  position and only the furthest point reached was updated.
- When a video reaches 90 % watched or a document 90 % read, the lesson is completed in the same request
  (`state: COMPLETED`).

Errors: `400 VALIDATION_ERROR`, `403 NOT_ENROLLED`, `403 LESSON_LOCKED`, `404 LESSON_NOT_FOUND`.

### 5.8 `POST /api/v1/learning/courses/{courseId}/lessons/{lessonId}/complete`

Optional body `{ "recordedAt": "2026-10-18T10:25:11Z" }`. Safe to repeat: a completed lesson stays as it is.

Response `200 OK`:

```json
{
  "lessonId": "bb22...",
  "completedAt": "2026-10-18T10:25:11Z",
  "courseProgress": { "courseId": "4b6e...", "percent": 38, "completedLessons": 7, "totalLessons": 18, "status": "ACTIVE" },
  "nextLessonId": "cc33..."
}
```

`nextLessonId` is `null` after the last lesson. `courseProgress.status` becomes `COMPLETED` with the last lesson.
Errors: `403 NOT_ENROLLED`, `403 LESSON_LOCKED`, `404 LESSON_NOT_FOUND`, `422 COMPLETION_THRESHOLD_NOT_MET`.

### 5.9 `GET /api/v1/learning/courses/{courseId}/resume`

```json
{ "courseId": "4b6e...", "lessonId": "bb22...", "positionSeconds": null, "positionPercent": 60, "reason": "LAST_LESSON" }
```

| `reason` | Lesson returned |
|---|---|
| `LAST_LESSON` | The lesson studied last, with its saved position |
| `NOT_STARTED` | No lesson opened yet: the first lesson not completed |
| `LAST_LESSON_REMOVED` | The last lesson was removed from the course: the first lesson not completed |
| `COURSE_COMPLETED` | Everything completed: the first lesson, for review |

Errors: `403 NOT_ENROLLED`.

### 5.10 `GET /api/v1/learning/courses/{courseId}/progress`

```json
{ "courseId": "4b6e...", "percent": 38, "completedLessons": 7, "totalLessons": 18, "status": "ACTIVE" }
```

Calculated from the lessons the course has now (FR-LRN-13). Errors: `403 NOT_ENROLLED`.

### 5.11 `POST /api/v1/learning/sync`

Sends operations recorded offline (UC-OFF-04). At most 100 per request.

Request:

```json
{
  "operations": [
    {
      "operationId": "5f0c7e1a-9b2d-4c55-8a51-2f7b0f4c9d10",
      "type": "SAVE_POSITION",
      "courseId": "4b6e...", "lessonId": "cc33...",
      "positionSeconds": null, "positionPercent": 100,
      "recordedAt": "2026-10-18T08:01:00Z"
    },
    {
      "operationId": "a3c1d2e4-1111-4b22-9c33-444455556666",
      "type": "COMPLETE_LESSON",
      "courseId": "4b6e...", "lessonId": "bb22...",
      "recordedAt": "2026-10-18T07:59:05Z"
    }
  ]
}
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `operationId` | UUID | yes | Created on the device (`crypto.randomUUID()`); never reused |
| `type` | string | yes | `SAVE_POSITION` or `COMPLETE_LESSON` (offline quizzes are Could, FR-OFF-08) |
| `courseId`, `lessonId` | UUID | yes | |
| `positionSeconds`, `positionPercent` | integer | for `SAVE_POSITION` | as in 5.7 |
| `recordedAt` | timestamp | yes | When it happened on the device |

Response `200 OK` — one result per operation, **in the order sent**, and the progress of each course touched:

```json
{
  "results": [
    { "operationId": "5f0c7e1a-9b2d-4c55-8a51-2f7b0f4c9d10", "status": "APPLIED", "code": null },
    { "operationId": "a3c1d2e4-1111-4b22-9c33-444455556666", "status": "APPLIED", "code": null }
  ],
  "progress": [
    { "courseId": "4b6e...", "percent": 44, "completedLessons": 8, "totalLessons": 18, "status": "ACTIVE" }
  ]
}
```

| `status` | Meaning | What the device does (SRS 9.5) |
|---|---|---|
| `APPLIED` | Applied now | Mark Synced, remove from the queue |
| `DUPLICATE` | This `operationId` was already applied (resend) | Mark Synced, remove |
| `IGNORED` | A further position is already stored (BR-OFF-02) | Mark Synced, remove |
| `REJECTED` | A rule failed; `code` says which (`NOT_ENROLLED`, `LESSON_NOT_FOUND`, `COMPLETION_THRESHOLD_NOT_MET`, …) | Mark Rejected, show the reason |

How the server applies them: sorted by `recordedAt`; each operation in its own transaction, so one rejected
operation never fails the others; positions keep the furthest; completions are never reverted.

Errors for the whole request: `400 VALIDATION_ERROR`, `400 SYNC_BATCH_TOO_LARGE`, `401`.

### 5.12 `GET /api/v1/learning/courses/{courseId}/learners?status=&page=&size=` *(Could)*

For the course team (FR-LRN-12). `status` optional: `ACTIVE`, `COMPLETED`, `DROPPED`.

```json
{
  "content": [
    {
      "userId": "3f6c2a1e-8b1d-4c1e-9a55-2f0d7c9b1e42", "status": "ACTIVE",
      "progressPercent": 38, "completedLessons": 7, "totalLessons": 18,
      "enrolledAt": "2026-10-01T03:00:00Z", "lastAccessedAt": "2026-10-18T09:58:02Z", "completedAt": null
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

Errors: `403 NOT_COURSE_TEAM`, `404 COURSE_NOT_FOUND`.

## 6. Client integration notes (React / PWA)

1. Course page: call 3; 404 → show **Enrol** (endpoint 1), 200 → show **Continue** (endpoint 9).
2. Player: on open call 6, then 7 with position 0; then 7 every 15 s, on pause, on `visibilitychange` and before
   leaving. Show the check mark from the response `state`.
3. Offline (UC-OFF-04): instead of 7 and 8, put an operation in the IndexedDB queue with a new
   `crypto.randomUUID()` and `recordedAt = new Date().toISOString()`; update the screen from local data.
4. Reconnection (UC-OFF-06): on the `online` event or app start, refresh the access token if needed
   (auth-api.md, section 6, note 5), send the queue in chunks of 100 to endpoint 11, apply the table of 5.11;
   on network errors retry after 1, 2, 4 … 60 s.
5. Never reuse an `operationId`; resending the same one is safe and answers `DUPLICATE`.

## 7. Configuration

| Property | Default | Notes |
|---|---|---|
| `app.learning.sequential-unlock` | `false` | OQ-02. `true` = a lesson opens only after the earlier ones are completed |
| `app.learning.completion-threshold-percent` | `90` | BR-LRN-02 |
| `app.dev.allow-user-id-header` | `false` | Local testing only: accept `X-User-Id` / `X-User-Role` instead of a token. Never on staging or production |

## 8. Contracts with other modules

**Needed from the Course module (Tây, Minh)** — interface `course.CourseApi`, already in the branch:

| Method | Used for |
|---|---|
| `Optional<CourseRef> findCourse(UUID)` | Enrol checks, titles |
| `Map<UUID, CourseRef> findCourses(Collection<UUID>)` | My Courses cards |
| `List<LessonRef> findOrderedLessons(UUID courseId)` | Order, progress, outline (chapter position, then lesson position) |
| `Map<UUID, LessonRef> findLessons(Collection<UUID>)` | Title of the last lesson studied |
| `boolean isCourseTeamMember(UUID courseId, UUID userId)` | Course team cannot enrol; endpoint 12 |

`CourseRef` = `id, title, visibility, ownerId, ownerName, thumbnailUrl`;
`LessonRef` = `lessonId, courseId, chapterId, chapterTitle, chapterPosition, lessonPosition, title, type (VIDEO | DOCUMENT | TEXT), durationSeconds`.

**Needed from the auth module (Hạnh, Phú):** the access-token `sub` is the user id and `roles` gives
`ROLE_USER` / `ROLE_ADMIN` (already in auth-api.md); `/api/v1/learning/**` requires an authenticated user.

**Offered to other modules** — interface `learning.LearningApi` and events `learning.LearningEvents`:

| Member | Typical user |
|---|---|
| `isEnrolled(userId, courseId)` | Assessment (only enrolled learners take quizzes), Interaction (BR-INT-01) |
| `findEnrolment`, `findUserEnrolments`, `findCourseEnrolments`, `findLessonProgress` | Administration reports |
| `courseStats`, `allCourseStats`, `lessonCompletionCounts`, `platformStats` | Administration dashboard |
| Events `Enrolled`, `LeftCourse`, `LessonCompleted`, `CourseCompleted` | Interaction notifications (Could), Assessment |

## 9. Data

Tables `enrolments`, `lesson_progress`, `sync_operations` — Flyway script
`src/main/resources/db/migration/V20261018_1__learning_and_admin.sql`.

## 10. Roadmap

| Version | Change |
|---|---|
| 0.1 | First draft (numeric ids, own paths) — replaced |
| 0.2 | Aligned with SRS v0.4: UUIDs, `/api/v1/learning`, course roles, OQ defaults, BR-OFF-02 furthest wins |
| 0.3 | Integration with the real `CourseApi`; integration tests on PostgreSQL; client offline queue |
| later | Offline quiz attempts (FR-OFF-08, Could); explicit "not completed" (BR-OFF-02, Could) |

## 11. Flow diagrams

Sequence and activity diagrams for every use case are in
[docs/use-cases/learning-use-cases.md](../use-cases/learning-use-cases.md).

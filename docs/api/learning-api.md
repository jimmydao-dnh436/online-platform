# Learning API — Learning Module

Module: `learning` · Base path: `/api/v1/learning` · Version: 0.4 (2026-10-31)

Use cases: UC-LRN-01 to UC-LRN-06, UC-OFF-04, UC-OFF-06 — see [learning-use-cases.md](../use-cases/learning-use-cases.md). Tables: [learning-data-model.md](../data-model/learning-data-model.md).

## 1. Overview

The `learning` module lets a user enrol in a published course, study its lessons in the instructor's order, save the position, complete lessons and follow the progress. It is also the server side of the offline mode: operations recorded on the device while offline are sent to `/sync` and applied exactly once.

The lesson materials themselves (video URL, document file) are served by the Course module.

### Permissions

The platform role comes from the access token (auth-api.md, section 2). Learner and Instructor are roles **inside a course**, decided per request:

| Caller | May use |
|---|---|
| Any logged-in user with platform role `USER` | Endpoints 1 (in a course whose team they are not in), 3, 4 and 11 |
| A user enrolled in the course (Active or Completed) | Endpoints 2 and 5 to 10 for that course |
| A user who left the course (Dropped) | Endpoint 1 again (to enrol again); not endpoints 2 and 5 to 10 |
| A member of the course team (owner, instructor, teaching assistant) | Endpoint 12 for that course |
| `ADMIN` | Nothing here: Administrator accounts do not study (SRS 3.4) |

### Rules applied by this API

| Rule | Source | Applied as |
|---|---|---|
| Only Published courses can be enrolled in | BR-CRS-01, US-08 | 409 `COURSE_NOT_PUBLISHED` |
| Leaving keeps the progress; enrolling again restores it | OQ-05 | enrolment status `DROPPED`, then `ACTIVE` again |
| Lessons are shown in order, not locked | OQ-02 default | lesson state never `LOCKED` unless `app.learning.sequential-unlock=true` |
| Progress = completed lessons / lessons of the course, rounded down; 0 % for no lesson | BR-LRN-01 | `percent` field, calculated from the current lessons on every read, never stored |
| A video is completed automatically at 90 % watched; a document or slides at 90 % read | BR-LRN-02 | `app.learning.completion-threshold-percent=90` |
| A course is completed when every lesson is completed | FR-LRN-10 | enrolment status `COMPLETED` |
| A hidden course can still be studied by enrolled learners | OQ-04 default | no visibility check after enrolment |
| Offline: the furthest position wins; a completed lesson stays completed | BR-OFF-02 | `/sync` |
| Device times only order operations | BR-OFF-04 | times in the future are replaced by the server time |
| An offline operation takes effect at most once | FR-OFF-12 | `operationId` stored in `sync_operations` |

## 2. Conventions

- Content-type: `application/json; charset=utf-8`.
- Timestamps: ISO-8601 UTC (for example `2026-10-18T10:15:30Z`).
- Ids: every id (user, course, chapter, lesson, enrolment, offline operation) is a UUID. Course, chapter and lesson ids are issued by the Course module.
- `Authorization: Bearer <accessToken>` on every endpoint. Missing or invalid token: **401** with an empty body.
- Pagination: `page` (from 0, default 0) and `size` (default 20, at most 50). Response: `{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }`.
- Errors follow RFC 9457 Problem Details plus a `code` field; validation errors add an `errors` map:

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "You are already enrolled in this course",
  "instance": "/api/v1/learning/courses/4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b/enrolment",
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
| 409 | `COURSE_NOT_PUBLISHED` | The course is Draft or Hidden |
| 409 | `ALREADY_ENROLLED` | The caller is already enrolled (Active or Completed) |
| 409 | `ENROLMENT_COMPLETED` | Leaving a completed course |
| 409 | `CONCURRENT_UPDATE` | The same data was changed by another request at the same moment; retry |
| 422 | `COMPLETION_THRESHOLD_NOT_MET` | A video is marked completed before 90 % was watched |

## 3. Endpoint summary

### 3.1 EnrolmentController

| # | Method | Path | Auth | Use case | Description |
|---|---|---|---|---|---|
| 1 | POST | `/api/v1/learning/courses/{courseId}/enrolment` | Bearer | UC-LRN-01 | Enrol (201) or enrol again (200) |
| 2 | DELETE | `/api/v1/learning/courses/{courseId}/enrolment` | Bearer + enrolled | UC-LRN-01 | Leave the course |
| 3 | GET | `/api/v1/learning/courses/{courseId}/enrolment` | Bearer | UC-LRN-01 | My enrolment in this course (404 = not enrolled) |
| 4 | GET | `/api/v1/learning/my-courses` | Bearer | UC-LRN-02 | My Courses: in progress or completed |

### 3.2 StudyController

| # | Method | Path | Auth | Use case | Description |
|---|---|---|---|---|---|
| 5 | GET | `.../courses/{courseId}/outline` | Bearer + enrolled | UC-LRN-03 | Chapters and lessons with my state |
| 6 | GET | `.../courses/{courseId}/lessons/{lessonId}` | Bearer + enrolled | UC-LRN-03 | Open a lesson: saved position, previous and next |
| 7 | PUT | `.../courses/{courseId}/lessons/{lessonId}/position` | Bearer + enrolled | UC-LRN-04 | Save the position |
| 8 | POST | `.../courses/{courseId}/lessons/{lessonId}/complete` | Bearer + enrolled | UC-LRN-05 | Mark the lesson completed |
| 9 | GET | `.../courses/{courseId}/resume` | Bearer + enrolled | UC-LRN-04 | Where Continue goes |
| 10 | GET | `.../courses/{courseId}/progress` | Bearer + enrolled | UC-LRN-05 | Course progress |

### 3.3 SyncController and CourseLearnersController

| # | Method | Path | Auth | Use case | Description |
|---|---|---|---|---|---|
| 11 | POST | `/api/v1/learning/sync` | Bearer | UC-OFF-06 | Send the offline queue |
| 12 | GET | `.../courses/{courseId}/learners` | Bearer + course team | UC-LRN-06 | Learners and their progress (Could) |

`...` stands for `/api/v1/learning`.

## 4. Endpoint details

---

### 4.1 `POST /api/v1/learning/courses/{courseId}/enrolment` — Enrol

**UC-LRN-01** · Bearer · No body. Enrols the caller (FR-LRN-01).

**Response `201 Created`** (new enrolment) or **`200 OK`** (the caller had left and comes back; progress restored):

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

**Errors:** `403 ENROLMENT_FORBIDDEN`, `404 COURSE_NOT_FOUND`, `409 COURSE_NOT_PUBLISHED`, `409 ALREADY_ENROLLED`.

---

### 4.2 `DELETE /api/v1/learning/courses/{courseId}/enrolment` — Leave the course

**UC-LRN-01** · Bearer + enrolled · Leaves the course (FR-LRN-02). The progress is kept.

**Response `204 No Content`.**

**Errors:** `404 ENROLMENT_NOT_FOUND`, `409 ENROLMENT_COMPLETED`.

---

### 4.3 `GET /api/v1/learning/courses/{courseId}/enrolment` — My enrolment

**UC-LRN-01** · Bearer · The caller's enrolment, same body as 4.1. Used by the course detail page to show **Enrol** or **Continue**.

**Errors:** `404 ENROLMENT_NOT_FOUND` (never enrolled, or left).

---

### 4.4 `GET /api/v1/learning/my-courses` — My Courses

**UC-LRN-02** · Bearer · Sorted by the time the course was last studied, newest first (never studied: by enrolment time).

**Query parameters:**

| Parameter | Type | Required | Default | Description |
|---|---|---|---|---|
| `status` | enum | no | `ACTIVE` | `ACTIVE` (tab In progress) or `COMPLETED` (tab Completed) |
| `page` | int | no | `0` | Page (0-based) |
| `size` | int | no | `20` | Page size, maximum 50 |

**Response `200 OK`:**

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
      "lastLessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f42",
      "lastLessonTitle": "REST controllers",
      "lastAccessedAt": "2026-10-18T09:58:02Z"
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

**Errors:** `400 VALIDATION_ERROR` (for example `status=DROPPED`).

---

### 4.5 `GET /api/v1/learning/courses/{courseId}/outline` — Course outline

**UC-LRN-03** · Bearer + enrolled · Chapters and lessons in the instructor's order, each with the caller's state (see 5. `LessonType`, `LessonState`).

**Response `200 OK`:**

```json
{
  "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b",
  "courseTitle": "Java Spring Boot for Beginners",
  "progress": { "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b", "percent": 33, "completedLessons": 6, "totalLessons": 18, "status": "ACTIVE" },
  "chapters": [
    {
      "chapterId": "7c8d9e0f-1a2b-4c3d-8e4f-5a6b7c8d9e07",
      "title": "Getting started",
      "position": 1,
      "completedLessons": 1,
      "totalLessons": 3,
      "lessons": [
        { "lessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f41", "title": "Project setup", "type": "VIDEO", "position": 1, "durationSeconds": 540, "state": "COMPLETED" },
        { "lessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f42", "title": "REST controllers", "type": "TEXT", "position": 2, "durationSeconds": null, "state": "IN_PROGRESS" },
        { "lessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f43", "title": "Validation", "type": "DOCUMENT", "position": 3, "durationSeconds": null, "state": "NOT_STARTED" }
      ]
    }
  ]
}
```

**Errors:** `403 NOT_ENROLLED`.

---

### 4.6 `GET /api/v1/learning/courses/{courseId}/lessons/{lessonId}` — Open a lesson

**UC-LRN-03** · Bearer + enrolled · Read-only. Returns what the lesson page needs from this module; the player seeks to the saved position and saves that same position (endpoint 7). Position 0 is sent only when both position fields are null (the lesson was never studied): sending 0 for a lesson already studied would replace the saved position, because the newest position wins (4.7).

**Response `200 OK`:**

```json
{
  "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b",
  "lessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f42",
  "title": "REST controllers", "type": "TEXT",
  "durationSeconds": null, "state": "IN_PROGRESS",
  "positionSeconds": null, "positionPercent": 60,
  "previousLessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f41",
  "nextLessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f43"
}
```

**Errors:** `403 NOT_ENROLLED`, `403 LESSON_LOCKED` (`nextRequiredLessonId` in the body), `404 LESSON_NOT_FOUND`.

---

### 4.7 `PUT /api/v1/learning/courses/{courseId}/lessons/{lessonId}/position` — Save the position

**UC-LRN-04** · Bearer + enrolled · Called when the lesson opens (with the saved position returned by endpoint 6, or 0 if it is null), every 15 seconds while studying, on pause and when leaving the lesson.

**Request body:**

```json
{ "positionSeconds": 312, "positionPercent": null, "recordedAt": "2026-10-18T10:20:00Z" }
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `positionSeconds` | integer | one of the two | ≥ 0; for videos; values beyond the video length are cut to the length |
| `positionPercent` | integer | one of the two | 0–100; for documents (share of pages read), slides (share of slides viewed) and text (scroll) |
| `recordedAt` | timestamp | no | When the learner was at that position; server time if missing or in the future |

**Response `200 OK`:**

```json
{
  "lessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f41", "state": "IN_PROGRESS",
  "positionSeconds": 312, "positionPercent": null, "completedAt": null,
  "applied": true,
  "courseProgress": { "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b", "percent": 33, "completedLessons": 6, "totalLessons": 18, "status": "ACTIVE" }
}
```

- The newest position by `recordedAt` is kept. `applied: false` means the request was older than the stored position and only the furthest point reached was updated.
- When the furthest point reached of a video, a document or slides reaches 90 %, the lesson is completed in the same request, also when `applied` is false (`state: COMPLETED`).

**Errors:** `400 VALIDATION_ERROR`, `403 NOT_ENROLLED`, `403 LESSON_LOCKED`, `404 LESSON_NOT_FOUND`.

---

### 4.8 `POST /api/v1/learning/courses/{courseId}/lessons/{lessonId}/complete` — Mark the lesson completed

**UC-LRN-05** · Bearer + enrolled · Optional body `{ "recordedAt": "2026-10-18T10:25:11Z" }`. Safe to repeat: a completed lesson stays as it is (checked before the 90 % rule).

**Response `200 OK`:**

```json
{
  "lessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f42",
  "completedAt": "2026-10-18T10:25:11Z",
  "courseProgress": { "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b", "percent": 38, "completedLessons": 7, "totalLessons": 18, "status": "ACTIVE" },
  "nextLessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f43"
}
```

`nextLessonId` is `null` after the last lesson. `courseProgress.status` becomes `COMPLETED` with the last lesson.

**Errors:** `403 NOT_ENROLLED`, `403 LESSON_LOCKED`, `404 LESSON_NOT_FOUND`, `422 COMPLETION_THRESHOLD_NOT_MET`.

---

### 4.9 `GET /api/v1/learning/courses/{courseId}/resume` — Where Continue goes

**UC-LRN-04** · Bearer + enrolled · Returns the lesson to open and its saved position; `reason` says why this lesson was chosen (see 5. `ResumeReason`).

**Response `200 OK`:**

```json
{ "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b", "lessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f42", "positionSeconds": null, "positionPercent": 60, "reason": "LAST_LESSON" }
```

**Errors:** `403 NOT_ENROLLED`.

---

### 4.10 `GET /api/v1/learning/courses/{courseId}/progress` — Course progress

**UC-LRN-05** · Bearer + enrolled · Calculated from the lessons the course has now (FR-LRN-13). A Completed course stays Completed when lessons are added later, so its percent can be below 100.

**Response `200 OK`:**

```json
{ "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b", "percent": 38, "completedLessons": 7, "totalLessons": 18, "status": "ACTIVE" }
```

**Errors:** `403 NOT_ENROLLED`.

---

### 4.11 `POST /api/v1/learning/sync` — Send the offline queue

**UC-OFF-06** · Bearer · Sends operations recorded offline (UC-OFF-04). At most 100 per request.

**Request body:**

```json
{
  "operations": [
    {
      "operationId": "5f0c7e1a-9b2d-4c55-8a51-2f7b0f4c9d10",
      "type": "SAVE_POSITION",
      "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b", "lessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f43",
      "positionSeconds": null, "positionPercent": 100,
      "recordedAt": "2026-10-18T08:01:00Z"
    },
    {
      "operationId": "a3c1d2e4-1111-4b22-9c33-444455556666",
      "type": "COMPLETE_LESSON",
      "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b", "lessonId": "0d1e2f3a-4b5c-4d6e-8f7a-9b0c1d2e3f42",
      "recordedAt": "2026-10-18T07:59:05Z"
    }
  ]
}
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `operationId` | UUID | yes | Created on the device (`crypto.randomUUID()`); never reused |
| `type` | enum | yes | `SAVE_POSITION` or `COMPLETE_LESSON` (offline quizzes are Could, FR-OFF-08) |
| `courseId`, `lessonId` | UUID | yes | |
| `positionSeconds`, `positionPercent` | integer | for `SAVE_POSITION` | as in 4.7 |
| `recordedAt` | timestamp | yes | When it happened on the device |

**Response `200 OK`** — one result per operation, **in the order sent**, and the progress of each course touched:

```json
{
  "results": [
    { "operationId": "5f0c7e1a-9b2d-4c55-8a51-2f7b0f4c9d10", "status": "APPLIED", "code": null },
    { "operationId": "a3c1d2e4-1111-4b22-9c33-444455556666", "status": "APPLIED", "code": null }
  ],
  "progress": [
    { "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b", "percent": 44, "completedLessons": 8, "totalLessons": 18, "status": "ACTIVE" }
  ]
}
```

| `status` | Meaning | What the device does (SRS 9.5) |
|---|---|---|
| `APPLIED` | Applied now | Mark Synced, remove from the queue |
| `DUPLICATE` | This `operationId` was already processed (resend); the result repeats the stored outcome as `previousStatus` (`APPLIED`, `IGNORED` or `REJECTED`) with its `code` | Mark Synced, remove; if `previousStatus` is `REJECTED`: mark Rejected, show the reason |
| `IGNORED` | A further position is already stored (BR-OFF-02) | Mark Synced, remove |
| `REJECTED` | A field is invalid or a rule failed; `code` says which (`VALIDATION_ERROR`, `NOT_ENROLLED`, `LESSON_NOT_FOUND`, `COMPLETION_THRESHOLD_NOT_MET`, …) | Mark Rejected, show the reason |

Example of an operation sent again after it was rejected the first time:

```json
{ "operationId": "5f0c7e1a-9b2d-4c55-8a51-2f7b0f4c9d10", "status": "DUPLICATE", "previousStatus": "REJECTED", "code": "NOT_ENROLLED" }
```

**How the server applies them:**

- Operations are sorted by `recordedAt`.
- Each operation runs in its own transaction, which writes the change and its `sync_operations` row together. One rejected operation never fails the others, and a crash never applies an operation twice.
- If two requests carry the same `operationId` at the same time, the second violates the primary key and answers `DUPLICATE`.
- Positions keep the furthest; completions are never reverted.
- An operation with a missing or invalid field (other than `operationId`) is `REJECTED` with code `VALIDATION_ERROR` and is **not** stored in `sync_operations`, so it is checked again when it is sent again; the others are still applied.

**Errors for the whole request:** `400 VALIDATION_ERROR` (the body cannot be read, or an `operationId` is missing or not a UUID), `400 SYNC_BATCH_TOO_LARGE`, `401`.

---

### 4.12 `GET /api/v1/learning/courses/{courseId}/learners` — Learners and their progress *(Could)*

**UC-LRN-06** · Bearer + course team · For the course team (FR-LRN-12). The most recently active learners first.

**Query parameters:**

| Parameter | Type | Required | Default | Description |
|---|---|---|---|---|
| `status` | enum | no | — | `ACTIVE`, `COMPLETED` or `DROPPED` |
| `page` | int | no | `0` | Page (0-based) |
| `size` | int | no | `20` | Page size, maximum 50 |

**Response `200 OK`:**

```json
{
  "content": [
    {
      "userId": "3f6c2a1e-8b1d-4c1e-9a55-2f0d7c9b1e42", "learnerName": "Tran Thi B", "status": "ACTIVE",
      "progressPercent": 38, "completedLessons": 7, "totalLessons": 18,
      "enrolledAt": "2026-10-01T03:00:00Z", "lastAccessedAt": "2026-10-18T09:58:02Z", "completedAt": null
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

**Errors:** `403 NOT_COURSE_TEAM`, `404 COURSE_NOT_FOUND`.

## 5. Reference data types

### EnrolmentStatus

| Value | Description |
|---|---|
| `ACTIVE` | Enrolled and studying. |
| `COMPLETED` | Every lesson was completed (FR-LRN-10); stays Completed when lessons are added later. |
| `DROPPED` | The learner left the course; the progress is kept for a later enrolment. |

### LessonType

| Value | Position sent | Completed by |
|---|---|---|
| `VIDEO` | `positionSeconds` | the furthest point reaching 90 % of the duration |
| `DOCUMENT` | `positionPercent` (share of pages read) | 90 % read, or Mark as completed |
| `SLIDES` | `positionPercent` (share of slides viewed) | 90 % viewed, or Mark as completed |
| `TEXT` | `positionPercent` (scroll) | Mark as completed |

### LessonState

| Value | Description |
|---|---|
| `COMPLETED` | The lesson is completed. |
| `IN_PROGRESS` | A position was saved; not completed. |
| `NOT_STARTED` | Never opened. |
| `LOCKED` | Only when locking is on (OQ-02): an earlier lesson is not completed. |

### ResumeReason

| Value | Lesson returned |
|---|---|
| `LAST_LESSON` | The lesson studied last, with its saved position |
| `NOT_STARTED` | No lesson opened yet: the first lesson not completed |
| `LAST_LESSON_REMOVED` | The last lesson was removed from the course: the first lesson not completed |
| `COURSE_COMPLETED` | Everything completed: the first lesson, for review |

### SyncOperationType and SyncResultStatus

- Operation types: `SAVE_POSITION`, `COMPLETE_LESSON`.
- Result statuses: `APPLIED`, `DUPLICATE`, `IGNORED`, `REJECTED` (see 4.11).

### CourseProgress

`{ "courseId", "percent", "completedLessons", "totalLessons", "status" }` — returned by endpoints 5, 7, 8, 10 and 11. `percent` = `completedLessons` × 100 / `totalLessons`, rounded down; 0 when the course has no lesson.

## 6. Client integration notes (React / PWA)

1. Course page: call 3; 404 → show **Enrol** (endpoint 1), 200 → show **Continue** (endpoint 9).
2. Player: on open call 6, seek to the saved position, then call 7 with that position (0 only if the lesson was never studied); then 7 every 15 s, on pause, on `visibilitychange` and before leaving. Show the check mark from the response `state`.
3. Offline (UC-OFF-04): instead of 7 and 8, put an operation in the IndexedDB queue with a new `crypto.randomUUID()` and `recordedAt = new Date().toISOString()`; update the screen from local data.
4. Reconnection (UC-OFF-06): on the `online` event or app start, refresh the access token if needed (auth-api.md, section 6, note 5), send the queue in chunks of 100 to endpoint 11, apply the status table of 4.11; on network errors retry after 1, 2, 4 … 60 s.
5. Never reuse an `operationId`; resending the same one is safe, changes nothing and answers `DUPLICATE`.

## 7. Configuration and other modules

### Configuration

| Property | Default | Notes |
|---|---|---|
| `app.learning.sequential-unlock` | `false` | OQ-02. `true` = a lesson opens only after the earlier ones are completed |
| `app.learning.completion-threshold-percent` | `90` | BR-LRN-02 |
| `app.dev.allow-user-id-header` | `false` | Local testing only: accept `X-User-Id` / `X-User-Role` instead of a token. Never on staging or production |

### Needed from other modules

Course module — interface `course.CourseApi` (every id is a `UUID`):

| Method | Used for |
|---|---|
| `Optional<CourseRef> findCourse(UUID courseId)` | Enrol checks, titles |
| `Map<UUID, CourseRef> findCourses(Collection<UUID>)` | My Courses cards |
| `List<LessonRef> findOrderedLessons(UUID courseId)` | Order, progress, outline (chapter position, then lesson position) |
| `Map<UUID, LessonRef> findLessons(Collection<UUID>)` | Title of the last lesson studied |
| `boolean isCourseTeamMember(UUID courseId, UUID userId)` | Course team cannot enrol; endpoint 12 |

- `CourseRef` = `id, title, visibility, ownerId, ownerName, thumbnailUrl`; `visibility` is the course status (`DRAFT`, `PUBLISHED` or `HIDDEN`, course-api.md); `ownerId` is a UUID.
- `LessonRef` = `lessonId, courseId, chapterId, chapterTitle, chapterPosition, lessonPosition, title, type, durationSeconds`.

Auth module: the access-token `sub` is the user id and `roles` gives `ROLE_USER` / `ROLE_ADMIN`; `/api/v1/learning/**` requires an authenticated user. The Account module gives the learner names shown by endpoint 12.

### Offered to other modules

Interface `learning.LearningApi` and events `learning.LearningEvents` (every id is a UUID):

| Member | Returns | Typical user |
|---|---|---|
| `boolean isEnrolled(userId, courseId)` | true for an Active or Completed enrolment | Assessment (only enrolled learners take quizzes), Interaction (BR-INT-01, discussions) |
| `Page<EnrolmentSummary> findCourseEnrolments(courseId, status, page)` | enrolments of a course, newest activity first | Interaction (announcements and deadline reminders to enrolled learners) |
| `PlatformEnrolmentStats platformStats(Instant now)` | platform figures, see below | Administration dashboard (UC-ADM-04) |
| `List<CourseEnrolmentStats> allCourseStats()` | one row per course with at least one enrolment, see below | Administration dashboard (UC-ADM-04) |
| Events `Enrolled`, `LeftCourse`, `LessonCompleted`, `CourseCompleted` | published after the commit | Interaction notifications (`COURSE_COMPLETED`), Assessment |

`EnrolmentSummary` = `enrolmentId, userId, courseId, status, progressPercent, completedLessons, totalLessons, enrolledAt, lastAccessedAt, completedAt`.

`PlatformEnrolmentStats`, calculated at `now`:

| Field | Meaning |
|---|---|
| `totalEnrolments` | Every enrolment ever made, whatever its status |
| `newEnrolmentsLast30Days` | Enrolments created in the 30 days before `now` |
| `completionsLast30Days` | Enrolments completed in the 30 days before `now` |
| `activeLearnersLast7Days` | Distinct learners who opened a lesson in the 7 days before `now` |

`CourseEnrolmentStats`, one per course:

| Field | Meaning |
|---|---|
| `courseId` | The course |
| `total` | All enrolments of the course |
| `active`, `completed`, `dropped` | Enrolments by status |
| `averageProgressPercent` | Mean progress of the Active and Completed enrolments; 0 when there is none |

The completion rate (`completed` / `total`) is calculated by the Administration module (BR-ADM-03).

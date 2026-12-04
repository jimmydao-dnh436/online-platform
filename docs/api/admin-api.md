# Admin API — Administration Module

Module: `admin` · Base path: `/api/v1/admin` · Version: 0.5 (2026-10-31)

Use cases: UC-ADM-01 to UC-ADM-05 — see [administration-use-cases.md](../use-cases/administration-use-cases.md). Tables: [admin-data-model.md](../data-model/admin-data-model.md).

## 1. Overview

The `admin` module gives the Administrator five functions: lock and unlock accounts, hide and restore courses, resolve reported comments, see a dashboard and read the audit log.

The module owns only the audit log. Accounts, courses, reports and enrolments belong to other modules; the Administration module reaches each of them through one public interface (section 6) and reads no table of another module (CON-10). Every change it makes writes one audit entry in the same transaction (FR-ADM-09).

### Permissions

The platform role comes from the access token (auth-api.md, section 2).

| Caller | May use |
|---|---|
| Platform role `ADMIN` (accounts created from seed data only) | Every endpoint of this API |
| Platform role `USER` | Nothing here: **403** |

The role is checked by the security configuration on `/api/v1/admin/**`. Course roles (owner, instructor, teaching assistant, learner) do not give access to this API.

### Rules applied by this API

| Rule | Source | Applied as |
|---|---|---|
| An Administrator cannot lock their own account or another Administrator account | proposed | 409 `CANNOT_LOCK_SELF`, 409 `CANNOT_LOCK_ADMIN` |
| Locking revokes the account's refresh tokens | FR-ACC-12 | done by the Account module in `changeStatus` |
| Administrator course transitions: Draft or Published → Hidden, Hidden → Published | course-api.md, section 1 | 409 `INVALID_VISIBILITY_CHANGE` otherwise |
| Restoring needs at least one chapter and one lesson with material | course-api.md, section 1 | 409 `COURSE_NOT_READY_TO_PUBLISH` |
| Remove content = comment removed, report Resolved; Dismiss = comment kept, report Dismissed | BR-INT-02 | endpoint 7 |
| A report is decided once | – | 409 `REPORT_ALREADY_RESOLVED` |
| Completion rate of a course = Completed enrolments / all its enrolments | BR-ADM-03 | endpoint 8 |
| Platform average = mean of the rates of the Published courses with at least one enrolment | BR-ADM-02, BR-ADM-03 | endpoint 8 |
| Every change writes one audit entry in the same transaction; asking for the current state changes nothing and writes none | FR-ADM-09, BR-ADM-01 | endpoints 2, 4, 7 |
| Audit entries hold no password, token or file content and are never changed or deleted by the application | BR-ADM-01, NFR-ADM-01 | no update or delete endpoint |
| The owner of a hidden course and the owner of a locked or unlocked account are told | BR-INT-03 | events `CourseHiddenByAdmin`, `AccountStatusChanged` (section 6); the Interaction module sends the notification |

## 2. Conventions

- Content-type: `application/json; charset=utf-8`.
- Timestamps: ISO-8601 UTC (for example `2026-10-29T10:15:30Z`).
- Ids: every id (user, course, report, comment, lesson, audit entry) is a UUID.
- `Authorization: Bearer <accessToken>` on every endpoint. Missing or invalid token: **401** with an empty body.
- Pagination: `page` (from 0, default 0) and `size` (default 20, at most 50). Response: `{ "content": [...], "page": { "size", "number", "totalElements", "totalPages" } }`.
- `reason` and `note` are optional, at most 500 characters, and are stored in the audit log.
- Errors follow RFC 9457 Problem Details plus a `code` field; validation errors add an `errors` map:

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "You cannot lock your own account",
  "instance": "/api/v1/admin/users/1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d/status",
  "code": "CANNOT_LOCK_SELF"
}
```

### Error codes

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Body or parameter invalid; `errors` names the fields |
| 401 | *(empty body)* | Missing, invalid or expired access token |
| 403 | *(empty body)* | The caller does not have the platform role `ADMIN` |
| 404 | `USER_NOT_FOUND` | The account does not exist |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `REPORT_NOT_FOUND` | The report does not exist |
| 409 | `CANNOT_LOCK_SELF` | The Administrator tries to change the status of their own account |
| 409 | `CANNOT_LOCK_ADMIN` | The account is another Administrator account |
| 409 | `INVALID_VISIBILITY_CHANGE` | Not an Administrator transition (Draft → Published) |
| 409 | `COURSE_NOT_READY_TO_PUBLISH` | Restore, but the course has no chapter or no lesson with material |
| 409 | `REPORT_ALREADY_RESOLVED` | The report is no longer Open |
| 503 | `FEATURE_NOT_READY` | The module that owns the data is not available |

## 3. Endpoint summary

### 3.1 AdminUserController

| # | Method | Path | Auth | Use case | Description |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/admin/users` | Bearer + ADMIN | UC-ADM-01 | List and search accounts |
| 2 | PATCH | `/api/v1/admin/users/{userId}/status` | Bearer + ADMIN | UC-ADM-01 | Lock or unlock an account |

### 3.2 AdminCourseModerationController

| # | Method | Path | Auth | Use case | Description |
|---|---|---|---|---|---|
| 3 | GET | `/api/v1/admin/courses` | Bearer + ADMIN | UC-ADM-02 | List and search courses of every status |
| 4 | PATCH | `/api/v1/admin/courses/{courseId}/visibility` | Bearer + ADMIN | UC-ADM-02 | Hide or restore a course |

### 3.3 AdminContentReportController

| # | Method | Path | Auth | Use case | Description |
|---|---|---|---|---|---|
| 5 | GET | `/api/v1/admin/reports` | Bearer + ADMIN | UC-ADM-03 | Reports by status (Open by default) |
| 6 | GET | `/api/v1/admin/reports/{reportId}` | Bearer + ADMIN | UC-ADM-03 | One report |
| 7 | POST | `/api/v1/admin/reports/{reportId}/resolution` | Bearer + ADMIN | UC-ADM-03 | Remove the content or dismiss the report |

### 3.4 AdminStatisticsController and AdminAuditLogController

| # | Method | Path | Auth | Use case | Description |
|---|---|---|---|---|---|
| 8 | GET | `/api/v1/admin/dashboard` | Bearer + ADMIN | UC-ADM-04 | Platform and course figures (Could) |
| 9 | GET | `/api/v1/admin/audit-log` | Bearer + ADMIN | UC-ADM-05 | Read the audit log (Could) |

## 4. Endpoint details

---

### 4.1 `GET /api/v1/admin/users` — List and search accounts

**UC-ADM-01** · Bearer + ADMIN · Accounts whose username, email or display name contains `q`, ignoring case (FR-ADM-01). Newest accounts first.

**Query parameters:**

| Parameter | Type | Required | Default | Description |
|---|---|---|---|---|
| `q` | string | no | — | Part of the username, email or display name |
| `status` | enum | no | — | `ACTIVE` or `LOCKED` |
| `page` | int | no | `0` | Page (0-based) |
| `size` | int | no | `20` | Page size, maximum 50 |

**Response `200 OK`:**

```json
{
  "content": [
    {
      "id": "3f6c2a1e-8b1d-4c1e-9a55-2f0d7c9b1e42",
      "username": "NguyenVanA",
      "email": "learner@example.com",
      "displayName": "Nguyen Van A",
      "platformRole": "USER",
      "status": "ACTIVE",
      "createdAt": "2026-09-30T08:15:00Z"
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

**Errors:** `400 VALIDATION_ERROR`, `503 FEATURE_NOT_READY`.

---

### 4.2 `PATCH /api/v1/admin/users/{userId}/status` — Lock or unlock an account

**UC-ADM-01** · Bearer + ADMIN · Changes the account status (FR-ADM-02).

**Request body:**

```json
{ "status": "LOCKED", "reason": "Spam in lesson discussions" }
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `status` | enum | **yes** | `ACTIVE` or `LOCKED` |
| `reason` | string | no | At most 500 characters |

**Response `200 OK`:** the account after the change, same object as in 4.1.

- `LOCKED`: the user can no longer log in or refresh (`403 ACCOUNT_LOCKED`, auth-api.md); the refresh tokens are revoked. An access token already issued stays valid until it expires (at most 15 minutes).
- Sending the current status changes nothing and writes no audit entry.
- `CANNOT_LOCK_SELF` and `CANNOT_LOCK_ADMIN` apply to `ACTIVE` as well as `LOCKED`: the status of an Administrator account is never changed through this API.
- Audit: `ACCOUNT_LOCKED` or `ACCOUNT_UNLOCKED`, target `ACCOUNT`, details `before` and `after`.
- Event `AdminEvents.AccountStatusChanged` after the commit; the Interaction module notifies the user.

**Errors:** `400 VALIDATION_ERROR`, `404 USER_NOT_FOUND`, `409 CANNOT_LOCK_SELF`, `409 CANNOT_LOCK_ADMIN`, `503 FEATURE_NOT_READY`.

---

### 4.3 `GET /api/v1/admin/courses` — List and search courses

**UC-ADM-02** · Bearer + ADMIN · Every course whatever its status, title containing `q`, ignoring case (FR-ADM-03). Most recently updated first.

**Query parameters:**

| Parameter | Type | Required | Default | Description |
|---|---|---|---|---|
| `q` | string | no | — | Part of the title |
| `status` | enum | no | — | `DRAFT`, `PUBLISHED` or `HIDDEN` |
| `page` | int | no | `0` | Page (0-based) |
| `size` | int | no | `20` | Page size, maximum 50 |

**Response `200 OK`:**

```json
{
  "content": [
    {
      "id": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b",
      "title": "Java Spring Boot for Beginners",
      "status": "PUBLISHED",
      "ownerId": "7a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c4d",
      "ownerName": "Tran Thi B",
      "thumbnailUrl": "https://storage.example/courses/4b6e/cover.webp"
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

**Errors:** `400 VALIDATION_ERROR`, `503 FEATURE_NOT_READY`.

---

### 4.4 `PATCH /api/v1/admin/courses/{courseId}/visibility` — Hide or restore a course

**UC-ADM-02** · Bearer + ADMIN · Changes the course status with the Administrator transitions of course-api.md (FR-ADM-04).

**Request body:**

```json
{ "visibility": "HIDDEN", "reason": "Copyright complaint" }
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `visibility` | enum | **yes** | `HIDDEN` or `PUBLISHED` |
| `reason` | string | no | At most 500 characters |

**Transitions:**

| Current status | Request `HIDDEN` | Request `PUBLISHED` |
|---|---|---|
| `DRAFT` | hide | 409 `INVALID_VISIBILITY_CHANGE` (only the course team publishes) |
| `PUBLISHED` | hide | no change |
| `HIDDEN` | no change | restore; 409 `COURSE_NOT_READY_TO_PUBLISH` without a chapter and a lesson with material |

**Response `200 OK`:** the course after the change, same object as in 4.3.

- A hidden course leaves the catalogue at once; learners already enrolled can still study it.
- "No change" writes no audit entry.
- Audit: `COURSE_HIDDEN` or `COURSE_RESTORED`, target `COURSE`, details `before` and `after`.
- Hiding publishes `AdminEvents.CourseHiddenByAdmin` after the commit; the Interaction module notifies the course owner.

**Errors:** `400 VALIDATION_ERROR`, `404 COURSE_NOT_FOUND`, `409 INVALID_VISIBILITY_CHANGE`, `409 COURSE_NOT_READY_TO_PUBLISH`, `503 FEATURE_NOT_READY`.

---

### 4.5 `GET /api/v1/admin/reports` — Reports by status

**UC-ADM-03** · Bearer + ADMIN · Reports of comments made by users (FR-ADM-05). Open reports come the oldest first, decided reports the newest first.

**Query parameters:**

| Parameter | Type | Required | Default | Description |
|---|---|---|---|---|
| `status` | enum | no | `OPEN` | `OPEN`, `RESOLVED` or `DISMISSED` |
| `page` | int | no | `0` | Page (0-based) |
| `size` | int | no | `20` | Page size, maximum 50 |

**Response `200 OK`:**

```json
{
  "content": [
    {
      "id": "8e9f0a1b-2c3d-4e5f-9a0b-1c2d3e4f5a6b",
      "commentId": "2c3d4e5f-6a7b-4c8d-9e0f-1a2b3c4d5e6f",
      "commentExcerpt": "first 200 characters of the comment",
      "commentAuthorId": "3f6c2a1e-8b1d-4c1e-9a55-2f0d7c9b1e42",
      "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b",
      "lessonId": "b2c3d4e5-f6a7-4b8c-9d0e-1f2a3b4c5d6e",
      "reporterId": "9a8b7c6d-5e4f-4a3b-8c2d-1e0f9a8b7c6d",
      "reason": "Insulting language",
      "status": "OPEN",
      "createdAt": "2026-10-27T14:02:00Z",
      "resolvedAt": null
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

**Errors:** `400 VALIDATION_ERROR`, `503 FEATURE_NOT_READY`.

---

### 4.6 `GET /api/v1/admin/reports/{reportId}` — One report

**UC-ADM-03** · Bearer + ADMIN · The report the Administrator opens before deciding. Same object as in 4.5.

**Errors:** `404 REPORT_NOT_FOUND`, `503 FEATURE_NOT_READY`.

---

### 4.7 `POST /api/v1/admin/reports/{reportId}/resolution` — Decide on a report

**UC-ADM-03** · Bearer + ADMIN · Removes the reported comment or dismisses the report (BR-INT-02).

**Request body:**

```json
{ "decision": "REMOVE_CONTENT", "note": "Insult against another learner" }
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `decision` | enum | **yes** | `REMOVE_CONTENT` or `DISMISS` |
| `note` | string | no | At most 500 characters |

| `decision` | Effect | Report status | Audit action |
|---|---|---|---|
| `REMOVE_CONTENT` | The comment is removed and no longer shown | `RESOLVED` | `REPORT_RESOLVED` |
| `DISMISS` | The comment stays | `DISMISSED` | `REPORT_DISMISSED` |

**Response `200 OK`:** the report after the decision, same object as in 4.5, with `resolvedAt` set.

- The Interaction module changes the report only while it is still `OPEN`. When two Administrators decide at the same moment, the second one receives `409 REPORT_ALREADY_RESOLVED`.
- Audit target `REPORT`; the note is stored as the reason.

**Errors:** `400 VALIDATION_ERROR`, `404 REPORT_NOT_FOUND`, `409 REPORT_ALREADY_RESOLVED`, `503 FEATURE_NOT_READY`.

---

### 4.8 `GET /api/v1/admin/dashboard` — Dashboard *(Could)*

**UC-ADM-04** · Bearer + ADMIN · No parameter. Figures of the platform and of every course with at least one enrolment, calculated at the moment of the request from the Learning and Course modules (FR-ADM-07). Courses with the most enrolments first.

**Response `200 OK`:**

```json
{
  "generatedAt": "2026-10-29T10:15:30Z",
  "figures": {
    "totalEnrolments": 310,
    "newEnrolmentsLast30Days": 85,
    "completionsLast30Days": 21,
    "activeLearnersLast7Days": 64,
    "averageCompletionRate": 0.27
  },
  "courses": [
    {
      "courseId": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b",
      "title": "Java Spring Boot for Beginners",
      "status": "PUBLISHED",
      "enrolments": 64,
      "active": 40,
      "completed": 18,
      "dropped": 6,
      "completionRate": 0.28,
      "averageProgressPercent": 47
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `totalEnrolments` | Every enrolment ever made, whatever its status |
| `newEnrolmentsLast30Days`, `completionsLast30Days` | Enrolments created, and enrolments completed, in the 30 days before `generatedAt` |
| `activeLearnersLast7Days` | Distinct learners who opened a lesson in the 7 days before `generatedAt` |
| `averageCompletionRate` | Mean of `completionRate` over the Published courses with at least one enrolment; 0 when there is none |
| `completionRate` | `completed` / `enrolments` of the course, from 0 to 1 |
| `averageProgressPercent` | Mean progress of the Active and Completed enrolments of the course |

A course that the Course module no longer returns is left out. With no enrolment, every figure is 0 and `courses` is empty.

**Errors:** `503 FEATURE_NOT_READY` (the Learning or the Course module is not available).

---

### 4.9 `GET /api/v1/admin/audit-log` — Read the audit log *(Could)*

**UC-ADM-05** · Bearer + ADMIN · Entries written by endpoints 2, 4 and 7 (FR-ADM-10). Newest first.

**Query parameters:**

| Parameter | Type | Required | Default | Description |
|---|---|---|---|---|
| `action` | enum | no | — | One of the six values of `AuditAction` |
| `targetId` | UUID | no | — | Id of an account, a course or a report: its history |
| `page` | int | no | `0` | Page (0-based) |
| `size` | int | no | `20` | Page size, maximum 50 |

**Response `200 OK`:**

```json
{
  "content": [
    {
      "id": "c1d2e3f4-a5b6-4c7d-8e9f-0a1b2c3d4e5f",
      "occurredAt": "2026-10-29T10:40:00Z",
      "actorId": "1a2b3c4d-5e6f-4a7b-8c9d-0e1f2a3b4c5d",
      "action": "ACCOUNT_LOCKED",
      "targetType": "ACCOUNT",
      "targetId": "3f6c2a1e-8b1d-4c1e-9a55-2f0d7c9b1e42",
      "reason": "Spam in lesson discussions",
      "details": { "before": "ACTIVE", "after": "LOCKED" }
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

**Errors:** `400 VALIDATION_ERROR`.

## 5. Reference data types

### AccountStatus (owned by the Account module)

| Value | Description |
|---|---|
| `ACTIVE` | Can log in and refresh tokens. |
| `LOCKED` | Blocked by an Administrator; data kept; login and refresh denied. |

### CourseStatus (owned by the Course module)

| Value | Description |
|---|---|
| `DRAFT` | Being prepared by the course team; not in the catalogue. |
| `PUBLISHED` | In the catalogue; learners can enrol. |
| `HIDDEN` | Not in the catalogue; learners already enrolled can still study it. |

### ReportStatus (owned by the Interaction module)

| Value | Description |
|---|---|
| `OPEN` | Waiting for a decision. |
| `RESOLVED` | The comment was removed. |
| `DISMISSED` | No violation; the comment stays. |

### ReportDecision

`REMOVE_CONTENT`, `DISMISS` (see 4.7).

### AuditAction and AuditTargetType

| `action` | `targetType` | Written by | Details |
|---|---|---|---|
| `ACCOUNT_LOCKED` | `ACCOUNT` | endpoint 2 | `before`, `after` |
| `ACCOUNT_UNLOCKED` | `ACCOUNT` | endpoint 2 | `before`, `after` |
| `COURSE_HIDDEN` | `COURSE` | endpoint 4 | `before`, `after` |
| `COURSE_RESTORED` | `COURSE` | endpoint 4 | `before`, `after` |
| `REPORT_RESOLVED` | `REPORT` | endpoint 7 | `commentId` |
| `REPORT_DISMISSED` | `REPORT` | endpoint 7 | `commentId` |

## 6. Other modules

### Needed from other modules

Each module offers one interface; the Administration module calls nothing else.

**Account module** — interface `shared.contract.AccountAdministration`:

| Method | Used for |
|---|---|
| `Page<UserAccountView> searchUsers(String q, String status, Pageable page)` | Endpoint 1 |
| `Optional<UserAccountView> findUser(UUID userId)` | Endpoint 2 checks |
| `UserAccountView changeStatus(UUID userId, String status)` | Endpoint 2; `LOCKED` also revokes the refresh tokens |

`UserAccountView` = `id, username, email, displayName, platformRole, status, createdAt`.

**Course module** — interface `course.CourseApi` (also used by the Learning module):

| Method | Used for |
|---|---|
| `Page<CourseRef> searchCourses(String q, String status, Pageable page)` | Endpoint 3, every status |
| `Optional<CourseRef> findCourse(UUID courseId)` | Endpoint 4 checks |
| `CourseRef changeStatusByAdmin(UUID courseId, String status)` | Endpoint 4; applies the Administrator transitions and the publish condition, raises `INVALID_VISIBILITY_CHANGE` or `COURSE_NOT_READY_TO_PUBLISH` |
| `Map<UUID, CourseRef> findCourses(Collection<UUID> ids)` | Endpoint 8, titles and status |

`CourseRef` = `id, title, visibility, ownerId, ownerName, thumbnailUrl`; `visibility` is the course status.

Proposed for the Course module (not in course-api.md yet): the course team cannot publish again a course hidden by an Administrator.

**Interaction module** — interface `shared.contract.ContentModeration`:

| Method | Used for |
|---|---|
| `Page<ContentReportView> findReports(String status, Pageable page)` | Endpoint 5 |
| `Optional<ContentReportView> findReport(UUID reportId)` | Endpoint 6; endpoint 7 checks |
| `ContentReportView resolve(UUID reportId, boolean removeContent, UUID adminId, String note)` | Endpoint 7; changes the report only while it is `OPEN` |

`ContentReportView` = the object of 4.5.

**Learning module** — interface `learning.LearningApi` (learning-api.md, section 7, "Offered to other modules"):

| Method | Used for |
|---|---|
| `PlatformEnrolmentStats platformStats(Instant now)` | Endpoint 8: `totalEnrolments`, `newEnrolmentsLast30Days`, `completionsLast30Days`, `activeLearnersLast7Days` |
| `List<CourseEnrolmentStats> allCourseStats()` | Endpoint 8: per course `courseId`, `total`, `active`, `completed`, `dropped`, `averageProgressPercent` |

`AccountAdministration` and `ContentModeration` live in the `shared` module, so `admin` does not depend on `auth` or `interaction`, and they do not depend on `admin` (no cycle).

### Offered to other modules

Events `admin.AdminEvents`, published only after the change is committed (a rolled-back change publishes nothing):

| Event | Published by | Fields | Used by |
|---|---|---|---|
| `AccountStatusChanged` | endpoint 2, when the status changes | `userId`, `newStatus`, `adminId`, `reason`, `occurredAt` | Interaction: `ACCOUNT_STATUS` notification to the user |
| `CourseHiddenByAdmin` | endpoint 4, when a course is hidden | `courseId`, `ownerId`, `adminId`, `reason`, `occurredAt` | Interaction: `COURSE_HIDDEN` notification to the owner (BR-INT-03) |

The audit log is read only through endpoint 9.

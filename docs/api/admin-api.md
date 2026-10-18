# Admin API — Administration Module

Module: `admin` · Base path: `/api/v1/admin` · Version: 0.2 · Owners: Nhân, Phúc

Use cases: UC-ADM-01 to UC-ADM-05 — see
[docs/use-cases/administration-use-cases.md](../use-cases/administration-use-cases.md).

## 1. Overview

The Administrator is a separate account with platform role `ADMIN` that handles violations of the platform
rules (SRS 3.2): lock and unlock accounts, hide and restore courses, resolve reported content (all Must), and
— as Could — see a dashboard, learner reports, CSV exports and the audit log.

The module owns no business data except the audit log. It acts through public interfaces of other modules
(CON-10) and records every change it makes in the audit log, in the same transaction (FR-ADM-09).

| Function | Owned by | Interface used |
|---|---|---|
| Account status | auth module | `shared.contract.AccountAdministration` (to be implemented by Hạnh, Phú) |
| Course visibility | course module | `course.CourseApi` (to be implemented by Tây, Minh) |
| Reports of inappropriate content | interaction module | `shared.contract.ContentModeration` (to be implemented by Tây, Minh) |
| Enrolment figures | learning module | `learning.LearningApi` (done) |

Until a module provides its interface, the endpoints that need it answer `503 FEATURE_NOT_READY`, so the
application starts and the other endpoints keep working.

## 2. Authorization

Every endpoint requires a valid access token **and** the platform role `ADMIN` (`ROLE_ADMIN`). The role is
checked by the security configuration of the auth module on `/api/v1/admin/**` and again by each controller
(NFR-SEC-04). Wrong role: `403` (empty body from the security filter, or `ADMIN_ONLY` from the controller).

## 3. Conventions and error codes

Conventions are those of auth-api.md, section 3 (JSON, UTC, UUIDs, RFC 9457 errors with `code`, paging
`page` / `size` with size 20 by default and at most 50).

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Body or parameter invalid (`errors` names the fields) |
| 401 | *(empty body)* | Missing, invalid or expired access token |
| 403 | *(empty)* or `ADMIN_ONLY` | The caller is not an Administrator |
| 404 | `USER_NOT_FOUND` | The account does not exist |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `REPORT_NOT_FOUND` | The report does not exist |
| 409 | `CANNOT_LOCK_SELF` | An Administrator tries to lock their own account |
| 409 | `CANNOT_LOCK_ADMIN` | The account to lock is an Administrator account |
| 409 | `INVALID_VISIBILITY_CHANGE` | The visibility change is not allowed (e.g. restore a Draft, hide an Archived course) |
| 409 | `REPORT_ALREADY_RESOLVED` | The report is no longer Open |
| 503 | `FEATURE_NOT_READY` | The module that owns the data does not provide its interface yet |

## 4. Endpoint summary

| # | Method | Path | Use case | Priority | Description |
|---|---|---|---|---|---|
| 1 | GET | `/api/v1/admin/users` | UC-ADM-01 | Must | List and search accounts |
| 2 | GET | `/api/v1/admin/users/{userId}` | UC-ADM-01 | Must | One account |
| 3 | PATCH | `/api/v1/admin/users/{userId}/status` | UC-ADM-01 | Must | Lock or unlock |
| 4 | GET | `/api/v1/admin/courses` | UC-ADM-02 | Must | List and search every course |
| 5 | PATCH | `/api/v1/admin/courses/{courseId}/visibility` | UC-ADM-02 | Must | Hide or restore a course |
| 6 | GET | `/api/v1/admin/reports` | UC-ADM-03 | Must | Reports by status (Open by default) |
| 7 | GET | `/api/v1/admin/reports/{reportId}` | UC-ADM-03 | Must | One report |
| 8 | POST | `/api/v1/admin/reports/{reportId}/resolution` | UC-ADM-03 | Must | Remove the content or dismiss |
| 9 | GET | `/api/v1/admin/dashboard` | UC-ADM-04 | Could | Platform figures and trend |
| 10 | GET | `/api/v1/admin/courses/{courseId}/statistics` | UC-ADM-04 | Could | Figures of one course |
| 11 | GET | `/api/v1/admin/users/{userId}/learning-report` | UC-ADM-04 | Could | Individual learner report |
| 12 | GET | `/api/v1/admin/courses/{courseId}/learners.csv` | UC-ADM-04 | Could | Learners of a course as CSV |
| 13 | GET | `/api/v1/admin/audit-log` | UC-ADM-05 | Could | View and filter the audit log |

## 5. Endpoint details

### 5.1 `GET /api/v1/admin/users?q=nam&status=ACTIVE&page=0&size=20`

| Parameter | Rules |
|---|---|
| `q` | Optional; part of the username, email or display name, ignoring case |
| `status` | Optional; `ACTIVE` or `LOCKED` |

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

Errors: `400 VALIDATION_ERROR`, `503 FEATURE_NOT_READY`.

### 5.2 `GET /api/v1/admin/users/{userId}`

One account, same object as in 5.1. Errors: `404 USER_NOT_FOUND`, `503 FEATURE_NOT_READY`.

### 5.3 `PATCH /api/v1/admin/users/{userId}/status`

Request:

```json
{ "status": "LOCKED", "reason": "Spam in lesson discussions" }
```

| Field | Type | Required | Rules |
|---|---|---|---|
| `status` | string | yes | `ACTIVE` or `LOCKED` |
| `reason` | string | no | At most 500 characters; stored in the audit log |

Response `200 OK`: the account after the change. Locking revokes the account's refresh tokens (FR-ACC-12),
so the user cannot log in or refresh any more (AT-06). Asking for the current status changes nothing and writes
no audit entry. Audit: `ACCOUNT_LOCKED` / `ACCOUNT_UNLOCKED` with `before` and `after`.

Errors: `400 VALIDATION_ERROR`, `404 USER_NOT_FOUND`, `409 CANNOT_LOCK_SELF`, `409 CANNOT_LOCK_ADMIN`,
`503 FEATURE_NOT_READY`.

### 5.4 `GET /api/v1/admin/courses?q=java&visibility=PUBLISHED&page=0&size=20`

Every course whatever its visibility (FR-ADM-03). `visibility` optional: `DRAFT`, `PUBLISHED`, `HIDDEN`, `ARCHIVED`.

```json
{
  "content": [
    {
      "id": "4b6e1f0a-2c3d-4e5f-8a9b-0c1d2e3f4a5b",
      "title": "Java Spring Boot for Beginners",
      "visibility": "PUBLISHED",
      "ownerId": "7a1b2c3d-...",
      "ownerName": "Nguyen Van A",
      "thumbnailUrl": "https://storage.example/courses/4b6e/cover.webp"
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

Errors: `400 VALIDATION_ERROR`.

### 5.5 `PATCH /api/v1/admin/courses/{courseId}/visibility`

Request:

```json
{ "visibility": "HIDDEN", "reason": "Copyright complaint" }
```

| From | To `HIDDEN` | To `PUBLISHED` |
|---|---|---|
| `DRAFT` | allowed | 409 (only the course team publishes) |
| `PUBLISHED` | allowed | no change |
| `HIDDEN` | no change | allowed (restore) |
| `ARCHIVED` | 409 | 409 |

Response `200 OK`: the course after the change. A hidden course leaves the catalogue at once; enrolled learners
can still study it (OQ-04). Audit: `COURSE_HIDDEN` / `COURSE_RESTORED`. Event `AdminEvents.CourseHiddenByAdmin`
lets the Interaction module notify the owner (BR-INT-03, Could).

Errors: `400 VALIDATION_ERROR`, `404 COURSE_NOT_FOUND`, `409 INVALID_VISIBILITY_CHANGE`.

### 5.6 `GET /api/v1/admin/reports?status=OPEN&page=0&size=20`

`status`: `OPEN` (default), `RESOLVED` or `DISMISSED`. Open reports come oldest first.

```json
{
  "content": [
    {
      "id": "8e9f0a1b-...",
      "commentId": "2c3d4e5f-...",
      "commentExcerpt": "first 200 characters of the comment",
      "commentAuthorId": "3f6c2a1e-...",
      "courseId": "4b6e1f0a-...",
      "lessonId": "bb22...",
      "reporterId": "9a8b7c6d-...",
      "reason": "Insulting language",
      "status": "OPEN",
      "createdAt": "2026-10-17T14:02:00Z",
      "resolvedAt": null
    }
  ],
  "page": { "size": 20, "number": 0, "totalElements": 1, "totalPages": 1 }
}
```

Errors: `400 VALIDATION_ERROR`, `503 FEATURE_NOT_READY`.

### 5.7 `GET /api/v1/admin/reports/{reportId}`

One report, same object. Errors: `404 REPORT_NOT_FOUND`, `503 FEATURE_NOT_READY`.

### 5.8 `POST /api/v1/admin/reports/{reportId}/resolution`

Request:

```json
{ "decision": "REMOVE_CONTENT", "note": "Insult against another learner" }
```

| `decision` | Effect (BR-INT-02) | Audit action |
|---|---|---|
| `REMOVE_CONTENT` | The comment is removed; report `RESOLVED` | `REPORT_RESOLVED` |
| `DISMISS` | The comment stays; report `DISMISSED` | `REPORT_DISMISSED` |

`note`: optional, at most 500 characters. Response `200 OK`: the report after the decision.

Errors: `400 VALIDATION_ERROR`, `404 REPORT_NOT_FOUND`, `409 REPORT_ALREADY_RESOLVED`, `503 FEATURE_NOT_READY`.

### 5.9 `GET /api/v1/admin/dashboard?from=2026-09-19&to=2026-10-18&granularity=WEEK` *(Could)*

`from`, `to`: dates (UTC), default the last 30 days, at most 366 days. `granularity`: `DAY` (default) or `WEEK`
(weeks start on Monday).

```json
{
  "range": { "from": "2026-09-19", "to": "2026-10-18", "granularity": "WEEK" },
  "figures": {
    "totalEnrolments": 310,
    "newEnrolments": 85,
    "completions": 21,
    "activeLearnersLast7Days": 64,
    "averageCompletionRate": 0.27
  },
  "trend": [
    { "periodStart": "2026-09-14", "newEnrolments": 12, "completions": 2 },
    { "periodStart": "2026-09-21", "newEnrolments": 20, "completions": 5 }
  ],
  "topCourses": [
    { "courseId": "4b6e...", "title": "Java Spring Boot for Beginners", "enrolments": 64, "completionRate": 0.28 }
  ]
}
```

- Completion rate of a course = Completed enrolments / all its enrolments (BR-ADM-03).
- `averageCompletionRate` = mean of those rates over Published courses with at least one enrolment (BR-ADM-02).

Errors: `400 VALIDATION_ERROR`.

### 5.10 `GET /api/v1/admin/courses/{courseId}/statistics` *(Could)*

```json
{
  "courseId": "4b6e...", "title": "Java Spring Boot for Beginners", "visibility": "PUBLISHED",
  "enrolments": 64, "active": 40, "completed": 18, "left": 6,
  "completionRate": 0.2813, "averageProgressPercent": 47,
  "lessons": [
    { "lessonId": "aa11...", "title": "Project setup", "order": 1, "completedCount": 55 },
    { "lessonId": "bb22...", "title": "REST controllers", "order": 2, "completedCount": 41 }
  ]
}
```

`lessons` shows how many learners completed each lesson, in course order — where learners stop.
Errors: `404 COURSE_NOT_FOUND`.

### 5.11 `GET /api/v1/admin/users/{userId}/learning-report` *(Could)*

```json
{
  "userId": "3f6c2a1e-...", "username": "NguyenVanA", "displayName": "Nguyen Van A",
  "courses": [
    {
      "courseId": "4b6e...", "title": "Java Spring Boot for Beginners", "status": "ACTIVE",
      "progressPercent": 38, "enrolledAt": "2026-10-01T03:00:00Z",
      "lastAccessedAt": "2026-10-18T09:58:02Z", "completedAt": null,
      "lessons": [ { "lessonId": "aa11...", "status": "COMPLETED", "completedAt": "2026-10-02T04:10:00Z" } ],
      "assessments": []
    }
  ]
}
```

`username` / `displayName` are null until the auth module implements `AccountAdministration`; `assessments`
stays empty until the Assessment module offers an API for grades (FR-ADM-08 depends on FR-ASM-15).
Errors: `404 USER_NOT_FOUND` (only when the account module is available).

### 5.12 `GET /api/v1/admin/courses/{courseId}/learners.csv` *(Could)*

`text/csv; charset=UTF-8` with a BOM so Excel shows Vietnamese text correctly; at most 10 000 rows.
Columns: `userId,status,progressPercent,completedLessons,totalLessons,enrolledAt,lastAccessedAt,completedAt`.
Errors: `404 COURSE_NOT_FOUND`.

### 5.13 `GET /api/v1/admin/audit-log?actorId=&action=&targetType=&targetId=&from=&to=&page=&size=` *(Could)*

All filters optional; `from` / `to` are timestamps. Newest first.

```json
{
  "content": [
    {
      "id": "c1d2e3f4-...",
      "occurredAt": "2026-10-18T10:40:00Z",
      "actorId": "1a2b3c4d-...",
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

Actions written by this module: `ACCOUNT_LOCKED`, `ACCOUNT_UNLOCKED`, `COURSE_HIDDEN`, `COURSE_RESTORED`,
`REPORT_RESOLVED`, `REPORT_DISMISSED`. Other modules can add entries by publishing `shared.AuditEvent`.
Entries are never changed or deleted by the application and are kept at least one year (NFR-ADM-01).

## 6. Contracts other modules implement

```java
// shared.contract.AccountAdministration — implemented by the auth module
Page<UserAccountView> searchUsers(String query, String status, Pageable pageable);
Optional<UserAccountView> findUser(UUID userId);
UserAccountView changeStatus(UUID userId, String newStatus);   // LOCKED also revokes refresh tokens

// course.CourseApi — implemented by the course module (in addition to the methods of learning-api.md 8)
Page<CourseRef> searchCourses(String query, String visibility, Pageable pageable);
CourseRef changeVisibilityByAdmin(UUID courseId, String newVisibility);

// shared.contract.ContentModeration — implemented by the interaction module
Page<ContentReportView> findReports(String status, Pageable pageable);
Optional<ContentReportView> findReport(UUID reportId);
ContentReportView resolve(UUID reportId, boolean removeContent, UUID adminId, String note);
```

The two shared contracts live in the `shared` module so that `admin` does not depend on `auth` or `interaction`
and they do not depend on `admin` (no cycle, NFR-MNT-01).

## 7. Data

Tables `audit_entries` and `audit_entry_details` — Flyway script
`src/main/resources/db/migration/V20261018_1__learning_and_admin.sql`.

## 8. Roadmap

| Version | Change |
|---|---|
| 0.2 | UC-ADM-01 to UC-ADM-03 (Must) and UC-ADM-04, UC-ADM-05 (Could) specified and implemented against the contracts |
| 0.3 | Connect the real implementations of the three contracts; integration tests |
| later | FR-ADM-06 manage course categories (Could) |

## 9. Flow diagrams

Sequence and activity diagrams for every use case are in
[docs/use-cases/administration-use-cases.md](../use-cases/administration-use-cases.md).

# Use Cases — Administration Module

Module: `admin` · Use cases: UC-ADM-01 to UC-ADM-05 · Owners: Nhân, Phúc · Version 0.2 (2026-10-18)

Format follows SRS section 8 (UC-ACC-01). Every use case has a sequence diagram and an activity diagram.
Endpoints are specified in [docs/api/admin-api.md](../api/admin-api.md).

| UC | Name | Priority of its FRs | Status |
|---|---|---|---|
| UC-ADM-01 | Manage user accounts | Must | Specified, implemented (needs `AccountAdministration` from the auth module) |
| UC-ADM-02 | Moderate courses | Must (FR-ADM-06 categories: Could, not covered) | Specified, implemented (needs `CourseApi`) |
| UC-ADM-03 | Resolve reported content | Must | Specified, implemented (needs `ContentModeration` from the interaction module) |
| UC-ADM-04 | View dashboard and learner reports | Could | Specified, implemented |
| UC-ADM-05 | Record and view audit log | Could | Specified, implemented |

The Administrator is a separate account with the platform role `ADMIN` that only handles violations of the
platform rules (SRS 3.2). Every endpoint checks the role on the server (FR-ACC-11, NFR-SEC-04). Every change made
by an Administrator writes an audit entry in the same transaction (FR-ADM-09, BR-ADM-01).

Proposed rules not yet in the SRS: an Administrator cannot lock their own account or another Administrator
account (Administrator accounts are managed by the operators, BR-ACC-04); an Administrator can hide a Draft or
Published course and can only restore a Hidden course to Published.

---

## UC-ADM-01: Manage User Accounts

| Field | Value |
|---|---|
| ID | UC-ADM-01 |
| Name | Manage User Accounts |
| Primary actor | Administrator |
| Goal | Find an account and lock or unlock it |
| Related FR | FR-ADM-01, FR-ADM-02 |
| Related US | US-15 |
| Preconditions | The Administrator is logged in (UC-ACC-02) |
| Trigger | The Administrator opens Users, searches, or selects Lock / Unlock |

**Main flow**

1. The Administrator opens Users and types part of a username, email or display name; may filter by status.
2. The system returns the matching accounts, 20 per page.
3. The Administrator opens an account and selects Lock, optionally with a reason.
4. The system checks the account exists, is not the Administrator's own account and is not an Administrator account.
5. The system sets the status to Locked; the account module revokes its refresh tokens.
6. The system writes the audit entry `ACCOUNT_LOCKED` with the reason and returns the account.
7. Unlock follows the same steps with status Active and the entry `ACCOUNT_UNLOCKED`.

**Alternate and exception flows**

- 1a. The caller is not an Administrator: 403.
- 4a. The account does not exist: 404 `USER_NOT_FOUND`.
- 4b. The Administrator tries to lock their own account: 409 `CANNOT_LOCK_SELF`.
- 4c. The target is an Administrator account: 409 `CANNOT_LOCK_ADMIN`.
- 4d. The account already has the requested status: nothing changes, no audit entry, 200.
- 5a. The account module does not provide `AccountAdministration` yet: 503 `FEATURE_NOT_READY`.

**Postconditions**

- A locked account cannot log in or refresh its session (FR-ACC-12, AT-06); its data is kept.
- One audit entry exists for each real change.

**Sequence diagram**

```mermaid
sequenceDiagram
    actor A as Administrator
    participant P as PWA admin pages
    participant C as AdminUserController
    participant S as UserAdministrationService
    participant AC as AccountAdministration (auth module)
    participant AL as AuditLogService
    participant DB as PostgreSQL
    A->>P: search users
    P->>C: GET /api/v1/admin/users?q=nam&status=ACTIVE
    C->>C: require role ADMIN
    C->>S: search(q, status, page)
    S->>AC: searchUsers(q, status, page)
    AC-->>P: 200 page of accounts
    A->>P: select Lock with a reason
    P->>C: PATCH /api/v1/admin/users/{userId}/status
    C->>S: changeStatus(adminId, userId, LOCKED, reason)
    S->>AC: findUser(userId)
    alt not found
        S-->>P: 404 USER_NOT_FOUND
    else own account or Administrator account
        S-->>P: 409 CANNOT_LOCK_SELF or CANNOT_LOCK_ADMIN
    else already Locked
        S-->>P: 200 unchanged
    else
        S->>AC: changeStatus(userId, LOCKED)
        AC->>DB: status Locked, revoke refresh tokens
        S->>AL: record ACCOUNT_LOCKED, reason, before and after
        AL->>DB: INSERT audit_entries
        S-->>P: 200 account
    end
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Administrator selects Lock or Unlock"]) --> B{"Caller is ADMIN?"}
    B -- no --> X1["403"]
    B -- yes --> C{"Account exists?"}
    C -- no --> X2["404 USER_NOT_FOUND"]
    C -- yes --> D{"Already in that status?"}
    D -- yes --> R(["Return the account unchanged"])
    D -- no --> E{"Locking own or an ADMIN account?"}
    E -- yes --> X3["409 CANNOT_LOCK_SELF or CANNOT_LOCK_ADMIN"]
    E -- no --> F["Change status; refresh tokens revoked when locked"]
    F --> G["Write audit entry with the reason"]
    G --> H(["Return the account"])
```

---

## UC-ADM-02: Moderate Courses

| Field | Value |
|---|---|
| ID | UC-ADM-02 |
| Name | Moderate Courses |
| Primary actor | Administrator |
| Goal | Find any course and hide it when it breaks the platform rules, or restore it |
| Related FR | FR-ADM-03, FR-ADM-04 (FR-ADM-06 manage categories is Could and not covered here) |
| Related US | US-15 |
| Preconditions | The Administrator is logged in |
| Trigger | The Administrator opens Courses, searches, or selects Hide / Restore |

**Main flow**

1. The Administrator opens Courses, types part of a title and may filter by visibility.
2. The system returns the matching courses whatever their visibility, 20 per page.
3. The Administrator selects Hide on a course, optionally with a reason.
4. The system checks the change is allowed: Draft or Published can be hidden.
5. The Course module sets the visibility to Hidden; the course leaves the catalogue at once (FR-CRS-11).
6. The system writes the audit entry `COURSE_HIDDEN` and publishes `CourseHiddenByAdmin` so the owner can be told
   (BR-INT-03).
7. Restore sets a Hidden course back to Published and writes `COURSE_RESTORED`.

**Alternate and exception flows**

- 1a. The visibility filter is not Draft, Published, Hidden or Archived: 400 `VALIDATION_ERROR`.
- 4a. The course does not exist: 404 `COURSE_NOT_FOUND`.
- 4b. The change is not allowed (restore a Draft, hide an Archived course): 409 `INVALID_VISIBILITY_CHANGE`.
- 4c. The course already has the requested visibility: nothing changes, 200.

**Postconditions**

- A hidden course is not in the catalogue; learners already enrolled can still study it (OQ-04).
- An audit entry exists for each change.

**Sequence diagram**

```mermaid
sequenceDiagram
    actor A as Administrator
    participant P as PWA admin pages
    participant C as AdminCourseModerationController
    participant S as CourseModerationService
    participant CA as CourseApi (Course module)
    participant AL as AuditLogService
    A->>P: select Hide with a reason
    P->>C: PATCH /api/v1/admin/courses/{courseId}/visibility
    C->>C: require role ADMIN
    C->>S: changeVisibility(adminId, courseId, HIDDEN, reason)
    S->>CA: findCourse(courseId)
    alt not found
        S-->>P: 404 COURSE_NOT_FOUND
    else change not allowed
        S-->>P: 409 INVALID_VISIBILITY_CHANGE
    else
        S->>CA: changeVisibilityByAdmin(courseId, HIDDEN)
        S->>AL: record COURSE_HIDDEN, reason, before and after
        S->>S: publish CourseHiddenByAdmin
        S-->>P: 200 course
    end
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Administrator selects Hide or Restore"]) --> B{"Course exists?"}
    B -- no --> X1["404 COURSE_NOT_FOUND"]
    B -- yes --> C{"Already in that visibility?"}
    C -- yes --> R(["Return the course unchanged"])
    C -- no --> D{"Hide from Draft or Published, or restore from Hidden?"}
    D -- no --> X2["409 INVALID_VISIBILITY_CHANGE"]
    D -- yes --> E["Course module changes the visibility"]
    E --> F["Write audit entry"]
    F --> G{"Hidden?"}
    G -- yes --> H["Publish event: tell the owner"]
    G -- no --> I(["Course back in the catalogue"])
    H --> J(["Course out of the catalogue"])
```

---

## UC-ADM-03: Resolve Reported Content

| Field | Value |
|---|---|
| ID | UC-ADM-03 |
| Name | Resolve Reported Content |
| Primary actor | Administrator |
| Goal | Decide on each report: remove the content, or dismiss the report |
| Related FR | FR-ADM-05 |
| Related US | US-15 |
| Preconditions | Reports exist (UC-INT-03); the Administrator is logged in |
| Trigger | The Administrator opens Reports |

**Main flow**

1. The Administrator opens Reports; the Open reports are listed, the oldest first.
2. The Administrator opens a report and reads the reported comment and the reason.
3. The Administrator selects **Remove content** or **Dismiss**, optionally with a note.
4. The system checks the report is still Open.
5. The Interaction module removes the comment and marks the report Resolved, or keeps the comment and marks it
   Dismissed (BR-INT-02).
6. The system writes the audit entry `REPORT_RESOLVED` or `REPORT_DISMISSED` and returns the report.

**Alternate and exception flows**

- 1a. The status filter is not Open, Resolved or Dismissed: 400 `VALIDATION_ERROR`.
- 4a. The report does not exist: 404 `REPORT_NOT_FOUND`.
- 4b. The report was already decided (for example by another Administrator): 409 `REPORT_ALREADY_RESOLVED`.
- 5a. The interaction module does not provide `ContentModeration` yet: 503 `FEATURE_NOT_READY`.

**Postconditions**

- The report is no longer Open; a removed comment is no longer shown; an audit entry exists.

**Sequence diagram**

```mermaid
sequenceDiagram
    actor A as Administrator
    participant P as PWA admin pages
    participant C as AdminContentReportController
    participant S as ReportModerationService
    participant M as ContentModeration (interaction module)
    participant AL as AuditLogService
    A->>P: open Reports
    P->>C: GET /api/v1/admin/reports?status=OPEN
    C->>S: list(OPEN, page)
    S->>M: findReports(OPEN, page)
    M-->>P: 200 page of reports
    A->>P: select Remove content
    P->>C: POST /api/v1/admin/reports/{reportId}/resolution
    C->>S: resolve(adminId, reportId, REMOVE_CONTENT, note)
    S->>M: findReport(reportId)
    alt not found
        S-->>P: 404 REPORT_NOT_FOUND
    else not Open
        S-->>P: 409 REPORT_ALREADY_RESOLVED
    else
        S->>M: resolve(reportId, removeContent, adminId, note)
        S->>AL: record REPORT_RESOLVED
        S-->>P: 200 report Resolved
    end
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Administrator opens Reports"]) --> B["List Open reports, oldest first"]
    B --> C["Open a report and read the comment"]
    C --> D{"Still Open?"}
    D -- no --> X["409 REPORT_ALREADY_RESOLVED"]
    D -- yes --> E{"Violation?"}
    E -- yes --> F["Remove the comment, report Resolved"]
    E -- no --> G["Keep the comment, report Dismissed"]
    F --> H["Write audit entry"]
    G --> H
    H --> I(["Report closed"])
```

---

## UC-ADM-04: View Dashboard and Learner Reports

| Field | Value |
|---|---|
| ID | UC-ADM-04 |
| Name | View Dashboard and Learner Reports |
| Primary actor | Administrator |
| Goal | See enrolment and completion figures of the platform, of a course and of a learner, and export them |
| Related FR | FR-ADM-07, FR-ADM-08, FR-ADM-11 (all Could) |
| Related US | US-15 |
| Preconditions | The Administrator is logged in |
| Trigger | The Administrator opens Dashboard, a course's statistics or a learner's report |

**Main flow**

1. The Administrator opens Dashboard and may choose a date range (default the last 30 days) and day or week.
2. The system returns total and new enrolments, completions, learners active in the last 7 days, the average
   completion rate of the published courses (BR-ADM-02, BR-ADM-03), the trend per day or week and the five
   courses with most enrolments.
3. The Administrator opens a course's statistics: enrolments by status, completion rate, average progress and how
   many learners completed each lesson, in course order.
4. The Administrator opens a learner's report: every enrolment with its status, progress and lesson completions
   (FR-ADM-08).
5. The Administrator may download the learners of a course as a CSV file (FR-ADM-11).

**Alternate and exception flows**

- 1a. The start is after the end, or the range covers more than 366 days: 400 `VALIDATION_ERROR`.
- 3a. The course does not exist: 404 `COURSE_NOT_FOUND`.
- 4a. Assessment grades appear only when the Assessment module offers an API; until then the list is empty.

**Postconditions**

- Nothing is changed; the figures match the stored records (SRS 13.2, FR-ADM-07).

**Sequence diagram**

```mermaid
sequenceDiagram
    actor A as Administrator
    participant P as PWA admin pages
    participant C as AdminStatisticsController
    participant S as AdminStatisticsService
    participant LA as LearningApi (Learning module)
    participant CA as CourseApi (Course module)
    A->>P: open Dashboard (last 30 days, by week)
    P->>C: GET /api/v1/admin/dashboard?from=&to=&granularity=WEEK
    C->>S: dashboard(from, to, WEEK)
    S->>LA: platformStats, allCourseStats, enrolmentTimes, completionTimes
    S->>CA: findCourses(courseIds)
    S->>S: average completion of Published courses, weekly buckets, top 5
    S-->>P: 200 figures, trend, top courses
    A->>P: download learners of a course
    P->>C: GET /api/v1/admin/courses/{courseId}/learners.csv
    C->>S: courseLearnersCsv(courseId)
    S->>LA: findCourseEnrolments pages of 500
    S-->>P: 200 text/csv
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Administrator opens Dashboard"]) --> B{"Valid range of at most 366 days?"}
    B -- no --> X["400 VALIDATION_ERROR"]
    B -- yes --> C["Collect enrolment figures from the Learning module"]
    C --> D["Keep Published courses with at least one enrolment"]
    D --> E["Average completion rate and trend per day or week"]
    E --> F["Show dashboard"]
    F --> G{"Open a course or a learner?"}
    G -- course --> H["Course statistics with completions per lesson"]
    G -- learner --> I["Learner report with every enrolment"]
    H --> J{"Download CSV?"}
    J -- yes --> K(["CSV file"])
    J -- no --> L(["Done"])
    I --> L
```

---

## UC-ADM-05: Record and View Audit Log

| Field | Value |
|---|---|
| ID | UC-ADM-05 |
| Name | Record and View Audit Log |
| Primary actors | System (records), Administrator (views) |
| Goal | Keep a permanent record of administrative actions and let Administrators search it |
| Related FR | FR-ADM-09, FR-ADM-10 (Could) |
| Related US | US-15 |
| Preconditions | – |
| Trigger | An administrative action succeeds; or the Administrator opens Audit log |

**Main flow (record)**

1. An administrative action succeeds (UC-ADM-01 to UC-ADM-03), or another module publishes an `AuditEvent`
   (for example the course team removing a comment).
2. The system stores who acted, the action, the target, the reason, details before and after, and the time in
   UTC (BR-ADM-01). Passwords, tokens and file contents are never stored.

**Main flow (view)**

1. The Administrator opens Audit log and may filter by actor, action, target type, target id and period.
2. The system returns the entries, the newest first, 20 per page.

**Alternate and exception flows**

- Record 2a. The action is rolled back: no entry is written (same transaction, or the event is delivered only
  after the publisher's commit).
- Record 2b. Storing an entry published by another module fails: Spring Modulith keeps the event and retries it.
- View 1a. A date is malformed: 400 `VALIDATION_ERROR`.

**Postconditions**

- Entries are never changed or deleted through the application and are kept at least one year (NFR-ADM-01, OQ-13).

**Sequence diagram**

```mermaid
sequenceDiagram
    participant S as Admin service (e.g. UserAdministrationService)
    participant M as Other module
    participant L as AuditEventListener
    participant AL as AuditLogService
    participant DB as PostgreSQL
    actor A as Administrator
    S->>AL: record(actor, action, target, reason, details)
    AL->>DB: INSERT audit_entries (same transaction as the action)
    M->>M: publish AuditEvent inside its transaction
    M-->>L: delivered after commit
    L->>AL: record(event)
    AL->>DB: INSERT audit_entries
    A->>AL: GET /api/v1/admin/audit-log?action=ACCOUNT_LOCKED
    AL->>DB: filtered query, newest first
    AL-->>A: 200 page of entries
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Administrative action or AuditEvent"]) --> B{"Action committed?"}
    B -- no --> X(["No entry"])
    B -- yes --> C["Store actor, action, target, reason, details, time"]
    C --> D(["Entry kept, never changed"])
    E(["Administrator opens Audit log"]) --> F["Apply filters"]
    F --> G["Show entries, newest first"]
```

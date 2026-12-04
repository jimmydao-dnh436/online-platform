# Use Cases — Administration

Module: `admin` · Use cases: UC-ADM-01 to UC-ADM-05 · Version 0.5 (2026-10-31)

Every use case has one activity diagram and one sequence diagram.
Endpoints are specified in [admin-api.md](../api/admin-api.md); the tables are in [admin-data-model.md](../data-model/admin-data-model.md).
Requirement codes (FR-…, BR-…, NFR-…, US-…, CON-…) refer to the SRS version 0.4 of 2026-10-17 (`SRS.md`); SRS 1.1-draft does not contain the Administration requirements yet.

| UC | Name | Priority of its FRs | Status |
|---|---|---|---|
| UC-ADM-01 | Manage user accounts | Must | Specified |
| UC-ADM-02 | Moderate courses | Must | Specified |
| UC-ADM-03 | Resolve reported content | Must | Specified |
| UC-ADM-04 | View the dashboard | Could | Specified |
| UC-ADM-05 | View the audit log | Could | Specified |

**The Administrator.** There is one platform role, `ADMIN`. Its accounts are created from seed data only, never through the API (auth-api.md, section 1). Learner, Instructor and teaching assistant are roles inside a course, not platform roles. The Administrator does not study or teach; they only handle violations of the platform rules: lock accounts, hide courses, resolve reports, and look at the figures and the audit log.

**Rules for every use case.**

- The server checks the platform role `ADMIN` on every request. A caller without it receives **403** and nothing happens. This check is not repeated in the flows below.
- The Administration module owns only the audit log. Accounts, courses and reports belong to the Account, Course and Interaction modules. The Administration module changes them only through one public interface per module and reads no table of another module (CON-10).
- Every change made in UC-ADM-01 to UC-ADM-03 writes one audit entry **in the same transaction** as the change. If the entry cannot be written, the change is cancelled too (FR-ADM-09, BR-ADM-01).
- A request that asks for the current state changes nothing and writes no audit entry.
- After the change is committed, locking or unlocking an account publishes the event `AccountStatusChanged`, and hiding a course publishes `CourseHiddenByAdmin`. The Interaction module turns them into notifications for the user or the course owner (BR-INT-03).
- If the module that owns the data is not available, the endpoint answers **503** `FEATURE_NOT_READY`. This is not repeated in the flows below.

**How to read the activity diagrams.** ● is the start and ◉ an end; every error branch ends at its own ◉. Conditions are written `[..]` on the arrows leaving a ◇ and exclude each other. Instead of swimlanes, each action starts with who performs it, and its fill shows the same: white = Administrator, blue = PWA, grey = Server.

**Use case diagram**

```mermaid
flowchart LR
    classDef actor fill:#fff,stroke:#333,color:#1d2733
    classDef uc fill:#f4f4f4,stroke:#333,color:#1d2733
    Admin["«actor»<br/><b>Administrator</b><br/>(platform role ADMIN)"]:::actor
    subgraph SYS["Online learning platform – Administration module"]
        U1(["UC-ADM-01<br/>Manage user accounts"]):::uc
        U2(["UC-ADM-02<br/>Moderate courses"]):::uc
        U3(["UC-ADM-03<br/>Resolve reported content"]):::uc
        U4(["UC-ADM-04<br/>View the dashboard"]):::uc
        U5(["UC-ADM-05<br/>View the audit log"]):::uc
    end
    Admin --- U1
    Admin --- U2
    Admin --- U3
    Admin --- U4
    Admin --- U5
```

**Rules not yet in the SRS or in other modules (proposed)**

- An Administrator cannot lock their own account or another Administrator account. Administrator accounts are managed through seed data.
- Hiding a Draft course is allowed (course-api.md, admin transitions) so that a course under review cannot be published meanwhile. Restoring always makes the course Published.
- The course team should not be able to publish again a course that an Administrator has hidden; otherwise hiding has no lasting effect. course-api.md does not have this rule yet.

**Not covered** (kept out on purpose): per-learner reports, trends over time, CSV export, course categories, complex audit filters. Quiz results are not on the dashboard because the Assessment module does not offer figures to other modules. The Interaction module also lets an Administrator delete any comment directly (`DELETE /api/v1/comments/{commentId}`, FR-INT-05); that action belongs to the Interaction module, is not one of these use cases and writes no audit entry. The audited way to remove a comment is UC-ADM-03.

---

## UC-ADM-01: Manage user accounts

| Field | Value |
|---|---|
| ID | UC-ADM-01 |
| Name | Manage User Accounts |
| Primary actor | Administrator |
| Goal | Find an account and lock or unlock it |
| Related FR | FR-ADM-01, FR-ADM-02 |
| Related US | US-15 |
| Preconditions | The Administrator is logged in (UC-ACC-02) |
| Trigger | The Administrator opens **Users**, or selects **Lock** / **Unlock** on an account |

**Main flow**

1. The Administrator opens Users and may type part of a username, email or display name and choose a status (Active or Locked).
2. The system returns the matching accounts, 20 per page, from the Account module.
3. The Administrator selects **Lock** (or **Unlock**) on an account and may type a reason.
4. The system checks that the account exists.
5. The system checks that it is neither the Administrator's own account nor another Administrator account.
6. The system checks that the account is not already in the requested status.
7. The Account module changes the status. Locking also revokes the account's refresh tokens.
8. The system writes the audit entry `ACCOUNT_LOCKED` (or `ACCOUNT_UNLOCKED`) with the reason and the status before and after.
9. After the commit, the system publishes `AccountStatusChanged`; the Interaction module notifies the user.
10. The system returns **200** with the account; the list shows the new status.

**Alternate and exception flows**

- 1a. The status filter is not `ACTIVE` or `LOCKED`: **400** `VALIDATION_ERROR`.
- 2a. No account matches: the list is empty.
- 3a. The requested status is missing or invalid, or the reason is longer than 500 characters: **400** `VALIDATION_ERROR`.
- 4a. The account does not exist: **404** `USER_NOT_FOUND`.
- 5a. It is the Administrator's own account: **409** `CANNOT_LOCK_SELF`.
- 5b. It is another Administrator account: **409** `CANNOT_LOCK_ADMIN`.
- 5a and 5b apply to Unlock as well: the status of an Administrator account is never changed through this API.
- 6a. The account already has the requested status: nothing changes, no audit entry; **200** with the account.

**Postconditions**

- **Success (lock):** the user can no longer log in or refresh the session (`403 ACCOUNT_LOCKED`, auth-api.md); an access token already issued stays valid until it expires (at most 15 minutes). The user's data is kept. The user is notified. One audit entry exists.
- **Success (unlock):** the user can log in again and is notified. One audit entry exists.
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef admin fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A1("Administrator: open <b>Users</b>, optionally type a search text and choose a status"):::admin --> M0{" "}
    M0 --> A2("PWA: GET /admin/users?q=&status=&page="):::pwa --> D1{" "}
    D1 -- "[status filter invalid]" --> X1("Server: answer 400 VALIDATION_ERROR"):::server --> E1(("●")):::final
    D1 -- "[filters valid]" --> B1("Server: get the matching accounts from the Account module and answer 200 with a page of 20"):::server
    B1 --> A3("PWA: show the list of accounts"):::pwa --> D2{" "}
    D2 -- "[search again or change page]" --> A4("Administrator: change the search text, the status or the page"):::admin --> M0
    D2 -- "[done]" --> E2(("●")):::final
    D2 -- "[account chosen]" --> A5("Administrator: select <b>Lock</b> or <b>Unlock</b> and optionally type a reason"):::admin
    A5 --> A6("PWA: PATCH /admin/users/{userId}/status"):::pwa --> D3{" "}
    D3 -- "[status missing or invalid, or reason over 500 characters]" --> X2("Server: answer 400 VALIDATION_ERROR"):::server --> E3(("●")):::final
    D3 -- "[body valid]" --> D4{" "}
    D4 -- "[account does not exist]" --> X3("Server: answer 404 USER_NOT_FOUND"):::server --> E4(("●")):::final
    D4 -- "[own account]" --> X4("Server: answer 409 CANNOT_LOCK_SELF"):::server --> E5(("●")):::final
    D4 -- "[another Administrator account]" --> X5("Server: answer 409 CANNOT_LOCK_ADMIN"):::server --> E6(("●")):::final
    D4 -- "[not an Administrator account, already in the requested status]" --> B2("Server: change nothing, write no audit entry, answer 200"):::server --> M1{" "}
    D4 -- "[not an Administrator account, in the other status]" --> B3("Server: the Account module changes the status (locking revokes the refresh tokens)"):::server
    B3 --> B4("Server: write the audit entry ACCOUNT_LOCKED or ACCOUNT_UNLOCKED in the same transaction"):::server
    B4 --> B7("Server: after the commit, publish AccountStatusChanged and answer 200"):::server --> M1
    M1 --> A7("PWA: show the account with its status"):::pwa --> E9(("●")):::final
    E9 ~~~ N["For every 4xx answer the PWA shows the error message."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor A as Administrator
    participant P as PWA
    participant C as AdminUserController
    participant S as UserAdministrationService
    participant AM as Account module
    participant DB as PostgreSQL
    A->>P: open Users, type a search text
    P->>C: GET /api/v1/admin/users<br/>?q=&status=&page=
    break status filter is not ACTIVE or LOCKED
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>S: search(q, status, page)
    S->>AM: searchUsers(q, status, page)
    AM-->>S: page of accounts
    S-->>C: page of accounts
    C-->>P: 200 page of accounts
    P-->>A: list of accounts
    A->>P: select Lock or Unlock, type a reason
    P->>C: PATCH /api/v1/admin/users<br/>/{userId}/status
    break status missing or invalid, or reason over 500 characters
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>S: changeStatus(adminId, userId, status, reason)
    S->>AM: findUser(userId)
    AM-->>S: account or empty
    break account does not exist
        S-->>C: error USER_NOT_FOUND
        C-->>P: 404 USER_NOT_FOUND
    end
    break account is the caller's own account
        S-->>C: error CANNOT_LOCK_SELF
        C-->>P: 409 CANNOT_LOCK_SELF
    end
    break account has platform role ADMIN
        S-->>C: error CANNOT_LOCK_ADMIN
        C-->>P: 409 CANNOT_LOCK_ADMIN
    end
    alt account already has the requested status
        S-->>C: account, unchanged (no audit entry)
        C-->>P: 200 account
    else status changes
        S->>AM: changeStatus(userId, status)
        AM-->>S: account after the change (refresh tokens revoked when LOCKED)
        S->>DB: INSERT audit_entries, audit_entry_details<br/>(ACCOUNT_LOCKED or ACCOUNT_UNLOCKED, reason, before, after)
        DB-->>S: inserted
        Note over S,DB: One transaction: if the audit entry cannot be written, the status change is rolled back
        S->>S: after the commit, publish AccountStatusChanged<br/>(the Interaction module notifies the user)
        S-->>C: account after the change
        C-->>P: 200 account
    end
    P-->>A: show the account with its status
```

---

## UC-ADM-02: Moderate courses

| Field | Value |
|---|---|
| ID | UC-ADM-02 |
| Name | Moderate Courses |
| Primary actor | Administrator |
| Goal | Find any course and hide it when it breaks the platform rules, or restore it |
| Related FR | FR-ADM-03, FR-ADM-04 |
| Related US | US-15 |
| Preconditions | The Administrator is logged in |
| Trigger | The Administrator opens **Courses**, or selects **Hide** / **Restore** on a course |

**Main flow**

1. The Administrator opens Courses and may type part of a title and choose a status (Draft, Published or Hidden).
2. The system returns the matching courses whatever their status, 20 per page, from the Course module.
3. The Administrator selects **Hide** (or **Restore** on a Hidden course) and may type a reason.
4. The system checks that the course exists and does not already have the requested status.
5. The Course module checks that the change is an Administrator transition (course-api.md): Draft or Published → Hidden, Hidden → Published. To restore, the course must have at least one chapter and one lesson with material.
6. The Course module changes the status. A hidden course leaves the catalogue at once.
7. The system writes the audit entry `COURSE_HIDDEN` (or `COURSE_RESTORED`) with the reason and the status before and after.
8. When the course was hidden, the system publishes `CourseHiddenByAdmin` after the commit; the Interaction module notifies the course owner.
9. The system returns **200** with the course; the list shows the new status.

**Alternate and exception flows**

- 1a. The status filter is not `DRAFT`, `PUBLISHED` or `HIDDEN`: **400** `VALIDATION_ERROR`.
- 2a. No course matches: the list is empty.
- 3a. The requested status is missing or not `HIDDEN` / `PUBLISHED`, or the reason is longer than 500 characters: **400** `VALIDATION_ERROR`.
- 4a. The course does not exist: **404** `COURSE_NOT_FOUND`.
- 4b. The course already has the requested status: nothing changes, no audit entry; **200** with the course.
- 5a. The change is Draft → Published (only the course team publishes a course): **409** `INVALID_VISIBILITY_CHANGE`.
- 5b. Restore, but the course has no chapter or no lesson with material: **409** `COURSE_NOT_READY_TO_PUBLISH`.

**Postconditions**

- **Success (hide):** the course is no longer in the catalogue and nobody can enrol; learners already enrolled can still study it (course-api.md, `HIDDEN`). The owner is notified. One audit entry exists.
- **Success (restore):** the course is Published and back in the catalogue. One audit entry exists.
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef admin fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A1("Administrator: open <b>Courses</b>, optionally type a title and choose a status"):::admin --> M0{" "}
    M0 --> A2("PWA: GET /admin/courses?q=&status=&page="):::pwa --> D1{" "}
    D1 -- "[status filter invalid]" --> X1("Server: answer 400 VALIDATION_ERROR"):::server --> E1(("●")):::final
    D1 -- "[filters valid]" --> B1("Server: get the matching courses of every status from the Course module and answer 200 with a page of 20"):::server
    B1 --> A3("PWA: show the list of courses"):::pwa --> D2{" "}
    D2 -- "[search again or change page]" --> A4("Administrator: change the title, the status or the page"):::admin --> M0
    D2 -- "[done]" --> E2(("●")):::final
    D2 -- "[course chosen]" --> A5("Administrator: select <b>Hide</b> or <b>Restore</b> and optionally type a reason"):::admin
    A5 --> A6("PWA: PATCH /admin/courses/{courseId}/visibility"):::pwa --> D3{" "}
    D3 -- "[visibility not HIDDEN or PUBLISHED, or reason over 500 characters]" --> X2("Server: answer 400 VALIDATION_ERROR"):::server --> E3(("●")):::final
    D3 -- "[body valid]" --> D4{" "}
    D4 -- "[course does not exist]" --> X3("Server: answer 404 COURSE_NOT_FOUND"):::server --> E4(("●")):::final
    D4 -- "[course already has the requested status]" --> B2("Server: change nothing, write no audit entry, answer 200"):::server --> M1{" "}
    D4 -- "[Draft to Published]" --> X4("Server: answer 409 INVALID_VISIBILITY_CHANGE"):::server --> E5(("●")):::final
    D4 -- "[Draft or Published to Hidden]" --> B3("Server: the Course module sets the course Hidden; it leaves the catalogue"):::server
    B3 --> B4("Server: write the audit entry COURSE_HIDDEN in the same transaction"):::server
    B4 --> B7("Server: after the commit, publish CourseHiddenByAdmin and answer 200"):::server --> M1
    D4 -- "[Hidden to Published]" --> D5{" "}
    D5 -- "[no chapter or no lesson with material]" --> X5("Server: answer 409 COURSE_NOT_READY_TO_PUBLISH"):::server --> E6(("●")):::final
    D5 -- "[at least one chapter and one lesson with material]" --> B5("Server: the Course module sets the course Published; it is back in the catalogue"):::server
    B5 --> B6("Server: write the audit entry COURSE_RESTORED in the same transaction and answer 200"):::server --> M1
    M1 --> A7("PWA: show the course with its status"):::pwa --> E9(("●")):::final
    E9 ~~~ N["For every 4xx answer the PWA shows the error message."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor A as Administrator
    participant P as PWA
    participant C as AdminCourseModerationController
    participant S as CourseModerationService
    participant CM as Course module
    participant DB as PostgreSQL
    A->>P: open Courses, type a title
    P->>C: GET /api/v1/admin/courses<br/>?q=&status=&page=
    break status filter is not DRAFT, PUBLISHED or HIDDEN
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>S: search(q, status, page)
    S->>CM: searchCourses(q, status, page)
    CM-->>S: page of courses (every status)
    S-->>C: page of courses
    C-->>P: 200 page of courses
    P-->>A: list of courses
    A->>P: select Hide or Restore, type a reason
    P->>C: PATCH /api/v1/admin/courses<br/>/{courseId}/visibility
    break visibility not HIDDEN or PUBLISHED, or reason over 500 characters
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>S: changeStatus(adminId, courseId, visibility, reason)
    S->>CM: findCourse(courseId)
    CM-->>S: course or empty
    break course does not exist
        S-->>C: error COURSE_NOT_FOUND
        C-->>P: 404 COURSE_NOT_FOUND
    end
    alt course already has the requested status
        S-->>C: course, unchanged (no audit entry)
        C-->>P: 200 course
    else status changes
        S->>CM: changeStatusByAdmin(courseId, visibility)
        CM-->>S: course after the change, or error
        break Draft to Published
            S-->>C: error INVALID_VISIBILITY_CHANGE
            C-->>P: 409 INVALID_VISIBILITY_CHANGE
        end
        break restore, but no chapter or no lesson with material
            S-->>C: error COURSE_NOT_READY_TO_PUBLISH
            C-->>P: 409 COURSE_NOT_READY_TO_PUBLISH
        end
        S->>DB: INSERT audit_entries, audit_entry_details<br/>(COURSE_HIDDEN or COURSE_RESTORED, reason, before, after)
        DB-->>S: inserted
        Note over S,DB: One transaction: if the audit entry cannot be written, the status change is rolled back
        opt course was hidden
            S->>S: after the commit, publish CourseHiddenByAdmin<br/>(the Interaction module notifies the owner)
        end
        S-->>C: course after the change
        C-->>P: 200 course
    end
    P-->>A: show the course with its status
```

---

## UC-ADM-03: Resolve reported content

| Field | Value |
|---|---|
| ID | UC-ADM-03 |
| Name | Resolve Reported Content |
| Primary actor | Administrator |
| Goal | Decide on each report: remove the reported comment, or dismiss the report |
| Related FR | FR-ADM-05 |
| Related US | US-15 |
| Preconditions | The Administrator is logged in; users have reported comments (Interaction module) |
| Trigger | The Administrator opens **Reports** |

**Main flow**

1. The Administrator opens Reports; the Open reports are listed, the oldest first, 20 per page.
2. Each report shows the beginning of the reported comment, its course and lesson, and the reporter's reason.
3. The Administrator opens one report; the system returns it from the Interaction module.
4. The Administrator selects **Remove content** or **Dismiss** and may type a note.
5. The system checks that the report exists and is still Open.
6. The Interaction module removes the comment and marks the report Resolved, or keeps the comment and marks the report Dismissed (BR-INT-02), and notifies the reporter.
7. The system writes the audit entry `REPORT_RESOLVED` (or `REPORT_DISMISSED`) with the note and the id of the comment.
8. The system returns **200** with the report; it leaves the list of Open reports.

**Alternate and exception flows**

- 1a. The Administrator chooses the status Resolved or Dismissed to see decided reports; they are listed the newest first and cannot be decided again.
- 1b. The status filter is not `OPEN`, `RESOLVED` or `DISMISSED`: **400** `VALIDATION_ERROR`.
- 1c. No report has the chosen status: the list is empty.
- 3a. The report does not exist (wrong id): **404** `REPORT_NOT_FOUND`.
- 4a. The decision is missing or not `REMOVE_CONTENT` / `DISMISS`, or the note is longer than 500 characters: **400** `VALIDATION_ERROR`.
- 5a. The report does not exist: **404** `REPORT_NOT_FOUND`.
- 5b. The report was already decided, for example by another Administrator a moment earlier: **409** `REPORT_ALREADY_RESOLVED`.

**Postconditions**

- **Success (remove content):** the comment is no longer shown; the report is Resolved; the reporter is notified. One audit entry exists.
- **Success (dismiss):** the comment stays; the report is Dismissed; the reporter is notified. One audit entry exists.
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef admin fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A1("Administrator: open <b>Reports</b> (status Open by default)"):::admin --> M0{" "}
    M0 --> A2("PWA: GET /admin/reports?status=&page="):::pwa --> D1{" "}
    D1 -- "[status filter invalid]" --> X1("Server: answer 400 VALIDATION_ERROR"):::server --> E1(("●")):::final
    D1 -- "[filter valid]" --> B1("Server: get the reports with that status from the Interaction module and answer 200 with a page of 20"):::server
    B1 --> A3("PWA: show the reports with the comment, the course and the reason"):::pwa --> D2{" "}
    D2 -- "[change status or page]" --> A4("Administrator: choose another status or page"):::admin --> M0
    D2 -- "[done]" --> E2(("●")):::final
    D2 -- "[Open report chosen]" --> A8("PWA: GET /admin/reports/{reportId}"):::pwa --> D5{" "}
    D5 -- "[report does not exist]" --> X5("Server: answer 404 REPORT_NOT_FOUND"):::server --> E6(("●")):::final
    D5 -- "[report found]" --> A9("PWA: show the comment, the course, the lesson and the reason"):::pwa
    A9 --> A5("Administrator: read the comment, select <b>Remove content</b> or <b>Dismiss</b> and optionally type a note"):::admin
    A5 --> A6("PWA: POST /admin/reports/{reportId}/resolution"):::pwa --> D3{" "}
    D3 -- "[decision missing or invalid, or note over 500 characters]" --> X2("Server: answer 400 VALIDATION_ERROR"):::server --> E3(("●")):::final
    D3 -- "[body valid]" --> D4{" "}
    D4 -- "[report does not exist]" --> X3("Server: answer 404 REPORT_NOT_FOUND"):::server --> E4(("●")):::final
    D4 -- "[report already Resolved or Dismissed]" --> X4("Server: answer 409 REPORT_ALREADY_RESOLVED"):::server --> E5(("●")):::final
    D4 -- "[report Open, decision REMOVE_CONTENT]" --> B2("Server: the Interaction module removes the comment and marks the report Resolved"):::server
    B2 --> B3("Server: write the audit entry REPORT_RESOLVED in the same transaction"):::server --> M1{" "}
    D4 -- "[report Open, decision DISMISS]" --> B4("Server: the Interaction module keeps the comment and marks the report Dismissed"):::server
    B4 --> B5("Server: write the audit entry REPORT_DISMISSED in the same transaction"):::server --> M1
    M1 --> B6("Server: answer 200 with the report"):::server --> A7("PWA: remove the report from the Open list"):::pwa --> E9(("●")):::final
    E9 ~~~ N["For every 4xx answer the PWA shows the error message."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor A as Administrator
    participant P as PWA
    participant C as AdminContentReportController
    participant S as ReportModerationService
    participant IM as Interaction module
    participant DB as PostgreSQL
    A->>P: open Reports
    P->>C: GET /api/v1/admin/reports<br/>?status=OPEN&page=
    break status filter is not OPEN, RESOLVED or DISMISSED
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>S: list(status, page)
    S->>IM: findReports(status, page)
    IM-->>S: page of reports (Open: oldest first)
    S-->>C: page of reports
    C-->>P: 200 page of reports
    P-->>A: reports with comment, course and reason
    A->>P: open one report
    P->>C: GET /api/v1/admin/reports/{reportId}
    C->>S: get(reportId)
    S->>IM: findReport(reportId)
    IM-->>S: report or empty
    break report does not exist
        S-->>C: error REPORT_NOT_FOUND
        C-->>P: 404 REPORT_NOT_FOUND
    end
    S-->>C: report
    C-->>P: 200 report
    P-->>A: comment, course, lesson and reason
    A->>P: select Remove content or Dismiss, type a note
    P->>C: POST /api/v1/admin/reports<br/>/{reportId}/resolution
    break decision missing or invalid, or note over 500 characters
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>S: resolve(adminId, reportId, decision, note)
    S->>IM: findReport(reportId)
    IM-->>S: report or empty
    break report does not exist
        S-->>C: error REPORT_NOT_FOUND
        C-->>P: 404 REPORT_NOT_FOUND
    end
    break report is already Resolved or Dismissed
        S-->>C: error REPORT_ALREADY_RESOLVED
        C-->>P: 409 REPORT_ALREADY_RESOLVED
    end
    S->>IM: resolve(reportId, removeContent, adminId, note)
    IM-->>S: report after the decision, or error
    Note over S,IM: The Interaction module changes the report only while it is still OPEN, so when two Administrators decide at the same moment the second one gets REPORT_ALREADY_RESOLVED. It also notifies the reporter
    break another Administrator decided first
        S-->>C: error REPORT_ALREADY_RESOLVED
        C-->>P: 409 REPORT_ALREADY_RESOLVED
    end
    alt decision REMOVE_CONTENT
        S->>DB: INSERT audit_entries, audit_entry_details<br/>(REPORT_RESOLVED, note, commentId)
        DB-->>S: inserted
    else decision DISMISS
        S->>DB: INSERT audit_entries, audit_entry_details<br/>(REPORT_DISMISSED, note, commentId)
        DB-->>S: inserted
    end
    Note over S,DB: One transaction: if the audit entry cannot be written, the decision is rolled back
    S-->>C: report after the decision
    C-->>P: 200 report
    P-->>A: remove the report from the Open list
```

---

## UC-ADM-04: View the dashboard

| Field | Value |
|---|---|
| ID | UC-ADM-04 |
| Name | View the Dashboard |
| Primary actor | Administrator |
| Goal | See on one page how many people enrol, how many complete and how far learners get, for the platform and for each course |
| Related FR | FR-ADM-07 (Could) |
| Related US | US-15 |
| Preconditions | The Administrator is logged in |
| Trigger | The Administrator opens **Dashboard** |

**Main flow**

1. The Administrator opens Dashboard.
2. The system gets from the Learning module the platform figures: all enrolments, enrolments and completions of the last 30 days, and learners active in the last 7 days.
3. The system gets from the Learning module the figures of every course that has at least one enrolment: enrolments by status and average progress.
4. The system gets the title and status of those courses from the Course module.
5. The system calculates the completion rate of each course and the average completion rate of the Published courses (BR-ADM-02, BR-ADM-03).
6. The system returns **200** with the figures and the courses, the most enrolled first.
7. The page shows the figures and a table of courses.

**Alternate and exception flows**

- 2a. Nobody has enrolled yet: every figure is 0 and the table of courses is empty.
- 4a. A course is no longer returned by the Course module (it was removed): it is left out of the table.

**Postconditions**

- **Success:** the figures are shown; nothing is changed. The figures match the stored enrolments at the moment of the request (FR-ADM-07).
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef admin fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A1("Administrator: open <b>Dashboard</b>"):::admin --> A2("PWA: GET /admin/dashboard"):::pwa
    A2 --> B1("Server: get the platform figures from the Learning module (all enrolments, last 30 days, active in the last 7 days)"):::server --> D1{" "}
    D1 -- "[no enrolment yet]" --> B2("Server: answer 200 with every figure 0 and no course"):::server --> M1{" "}
    D1 -- "[at least one enrolment]" --> B3("Server: get the figures of every course with an enrolment from the Learning module"):::server
    B3 --> B4("Server: get the title and status of these courses from the Course module; leave out courses it no longer returns"):::server
    B4 --> B5("Server: completion rate of each course and average over the Published courses"):::server
    B5 --> B6("Server: answer 200 with the figures and the courses, most enrolled first"):::server --> M1
    M1 --> A3("PWA: show the figures and the table of courses"):::pwa --> E9(("●")):::final
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor A as Administrator
    participant P as PWA
    participant C as AdminStatisticsController
    participant S as AdminStatisticsService
    participant LM as Learning module
    participant CM as Course module
    A->>P: open Dashboard
    P->>C: GET /api/v1/admin/dashboard
    C->>S: dashboard(now)
    S->>LM: platformStats(now)
    LM-->>S: total enrolments, new enrolments and completions of the last 30 days, active learners of the last 7 days
    alt no enrolment yet
        S-->>C: every figure 0, no course
    else at least one enrolment
        S->>LM: allCourseStats()
        LM-->>S: per course: enrolments by status, average progress
        S->>CM: findCourses(courseIds)
        CM-->>S: title and status of each course still present
        S->>S: completion rate per course = completed / enrolments, and its average over Published courses
        S-->>C: figures and courses, most enrolled first
    end
    C-->>P: 200 dashboard
    P-->>A: figures and table of courses
```

---

## UC-ADM-05: View the audit log

| Field | Value |
|---|---|
| ID | UC-ADM-05 |
| Name | View the Audit Log |
| Primary actor | Administrator |
| Goal | See which Administrator did what, to which account, course or report, when and why |
| Related FR | FR-ADM-09, FR-ADM-10 (Could) |
| Related US | US-15 |
| Preconditions | The Administrator is logged in. Entries were written by UC-ADM-01 to UC-ADM-03 |
| Trigger | The Administrator opens **Audit log** |

**Main flow**

1. The Administrator opens Audit log and may choose an action and paste the id of an account, a course or a report to see its history.
2. The system returns the matching entries, the newest first, 20 per page.
3. Each entry shows the time, the Administrator's id, the action, the target, the reason and the details (the status before and after, or the id of the reported comment).

**Alternate and exception flows**

- 1a. The action is not one of the six actions, or the target id is not a UUID: **400** `VALIDATION_ERROR`.
- 2a. No entry matches: the list is empty.

**Postconditions**

- **Success:** the entries are shown; nothing is changed. The application offers no way to change or delete an entry; entries are kept at least one year (NFR-ADM-01).
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef admin fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A1("Administrator: open <b>Audit log</b>, optionally choose an action and paste a target id"):::admin --> M0{" "}
    M0 --> A2("PWA: GET /admin/audit-log?action=&targetId=&page="):::pwa --> D1{" "}
    D1 -- "[action unknown or target id not a UUID]" --> X1("Server: answer 400 VALIDATION_ERROR"):::server --> E1(("●")):::final
    D1 -- "[filters valid]" --> B1("Server: read the matching audit entries, newest first, and answer 200 with a page of 20"):::server
    B1 --> A3("PWA: show the entries"):::pwa --> D2{" "}
    D2 -- "[change filters or page]" --> A4("Administrator: change the action, the target id or the page"):::admin --> M0
    D2 -- "[done]" --> E9(("●")):::final
    E9 ~~~ N["For every 4xx answer the PWA shows the error message."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor A as Administrator
    participant P as PWA
    participant C as AdminAuditLogController
    participant S as AuditLogService
    participant DB as PostgreSQL
    A->>P: open Audit log, choose filters
    P->>C: GET /api/v1/admin/audit-log<br/>?action=&targetId=&page=
    break action unknown or target id not a UUID
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>S: search(action, targetId, page)
    S->>DB: SELECT audit_entries (filters), newest first, 20 per page
    DB-->>S: page of entries
    S->>DB: SELECT audit_entry_details of these entries
    DB-->>S: details
    S-->>C: page of entries with details
    C-->>P: 200 page of entries
    P-->>A: entries
```

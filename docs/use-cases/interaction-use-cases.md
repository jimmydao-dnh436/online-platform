# Use Cases — Interaction Module

Module: `interaction` · Use cases: UC-INT-01 to UC-INT-05 · Version 1.0 (2026-10-30)

Format follows SRS section 8 (UC-ACC-01). Every use case has an activity diagram and at least one sequence
diagram. Endpoints are specified in [docs/api/interaction-api.md](../api/interaction-api.md). Business rules
(BR-…), functional requirements (FR-…) and use cases of other modules refer to the SRS and the other use-case
documents.

| UC | Name | Priority of its FRs | Status |
|---|---|---|---|
| UC-INT-01 | Discuss a lesson | Must | Specified, implemented |
| UC-INT-02 | Edit or delete a comment | Must | Specified, implemented |
| UC-INT-03 | Report and moderate inappropriate content | Must | Specified, implemented |
| UC-INT-04 | Receive and manage notifications | Must (FR-INT-10, 12 Could) | Specified, implemented (email adapter logs) |
| UC-INT-05 | Publish announcements and deadline reminders | Must (FR-INT-09 Could) | Specified, implemented |

Decisions applied by this module:

- A discussion has root comments and one reply level only. `parentCommentId` must reference a visible root
  comment of the same lesson.
- Deleting a comment is a soft delete (`status=REMOVED`): the row is kept so reports still show an excerpt.
  Deleting a root comment also removes its visible replies.
- Enrolled learners and the course team take part in a discussion; an Administrator may inspect any discussion.
  Only the author edits a comment; the author, the course team or an Administrator deletes it.
- A participant reports a comment, but not their own comment and not the same comment twice while a report is
  Open. The Administrator resolves reports through `shared.contract.ContentModeration` (UC-ADM-03).
- Notifications are created for comment replies, moderator removals, report resolutions, announcements,
  deadline reminders, course hiding, account status changes and course completion.
- In-app and email delivery follow the user's preferences. A user without a saved preference row receives every
  channel. The email channel is an adapter; the default adapter writes the message to the log until the auth
  module exposes email addresses.
- A deadline is reminded once, when it is due within 24 hours. An hourly scan looks for deadlines that have not
  been reminded yet.
- Courses, lessons and users are referenced by UUID without a cross-module foreign key (CON-10).

All Must flows are implemented. The Could requirements share the same tables and services: notification preferences,
the email channel and deadline reminders are not stubs, and the email channel sits behind the `EmailNotifier`
adapter so a real mail provider can replace the logging adapter without changing the business flow.

---

## UC-INT-01: Discuss a lesson

| Field | Value |
|---|---|
| ID | UC-INT-01 |
| Name | Discuss a Lesson |
| Primary actor | Learner or course-team member (an Administrator may inspect any discussion) |
| Goal | Read the discussion of a lesson, post a root comment or reply to a root comment |
| Related FR | FR-INT-01, FR-INT-02, FR-INT-03 |
| Preconditions | The user is logged in (UC-ACC-02); the lesson exists; the user is enrolled in the course or is a member of its course team |
| Trigger | The user opens a lesson discussion, or writes a comment or reply |

**Main flow (view the discussion)**

1. The user opens the discussion of a lesson.
2. The client sends `GET /api/v1/lessons/{lessonId}/discussion` with the optional `page` and `size` parameters.
3. The system resolves the lesson through `course.CourseApi`; an unknown lesson is **404 LESSON_NOT_FOUND**.
4. The system checks that the user is enrolled (`learning.LearningApi.isEnrolled`) or belongs to the course team
   (`course.CourseApi.isCourseTeamMember`); an Administrator bypasses the check.
5. The system loads the visible root comments of the lesson, oldest first, paged by root comment, and the visible
   replies of those roots, oldest first.
6. The system builds a `CommentResponse` for each root with its `replies`; removed comments and their replies are
   not returned.
7. The system returns **200** with the page of root comments.
8. The page renders the comments and the reply boxes.

**Main flow (post a comment or reply)**

1. The user writes a comment and submits it, or selects **Reply** on a root comment and submits the reply.
2. The client sends `POST /api/v1/lessons/{lessonId}/discussion` with
   `{ "content": "...", "parentCommentId": null }`; for a reply, `parentCommentId` is the root comment id.
3. The system repeats the lesson lookup and the participant check of the view flow (steps 3 and 4).
4. The system validates the body: `content` is required and at most 5 000 characters. For a reply, the parent
   must be a visible root comment of the same lesson.
5. The system saves the comment with status `VISIBLE`, the author, the lesson and course ids and the creation
   time.
6. If the comment is a reply and its author is not the parent author, the system creates a `COMMENT_REPLY`
   notification for the parent author, subject to that user's preferences (UC-INT-04).
7. The system returns **201 Created** with the new `CommentResponse` and `Location: /api/v1/comments/{id}`.
8. The page shows the comment in the discussion; a reply appears under its root comment.

**Alternate and exception flows**

- 1a. The user is not logged in: **401 UNAUTHENTICATED**.
- 3a. The lesson does not exist: **404 LESSON_NOT_FOUND**.
- 3b. The user is neither enrolled nor in the course team and is not an Administrator: **403 DISCUSSION_FORBIDDEN**.
- 4a. `content` is blank or longer than 5 000 characters: **400 VALIDATION_ERROR** with `errors.content`.
- 4b. `parentCommentId` is unknown, removed, belongs to another lesson or is itself a reply:
  **400 VALIDATION_ERROR** with `errors.parentCommentId` = "must be a visible root comment of the same lesson".
- 4c. The user replies to their own comment: the reply is saved and no `COMMENT_REPLY` notification is created.
- 5a. The requested page is beyond the last page: **200** with an empty `content` list.
- 6a. The parent author disabled in-app and email notifications: the reply is still saved and no notification is
  delivered.
- **Any step.** A missing or expired token returns **401**; a user who loses access while the page is open
  receives **403 DISCUSSION_FORBIDDEN** on the next request.

**Postconditions**

- **View:** the visible discussion is displayed; no data is changed.
- **Post:** a visible comment or reply exists; a reply notifies its parent author when that author is another user
  and has notifications enabled. Removed comments remain hidden.

**Activity diagram**

```mermaid
flowchart TD
    A(["User opens a lesson discussion"]) --> B["GET /api/v1/lessons/{lessonId}/discussion"]
    B --> C{"Logged in?"}
    C -- no --> X1["401 UNAUTHENTICATED"]
    C -- yes --> D{"Lesson exists?"}
    D -- no --> X2["404 LESSON_NOT_FOUND"]
    D -- yes --> E{"Enrolled, course team or Administrator?"}
    E -- no --> X3["403 DISCUSSION_FORBIDDEN"]
    E -- yes --> F["Load visible root comments and replies, oldest first"]
    F --> G(["Return 200 page and render the discussion"])
    G --> H{"User posts a comment or reply?"}
    H -- no --> Z(["Done"])
    H -- yes --> I["Validate content and parentCommentId"]
    I --> J{"Valid?"}
    J -- no --> X4["400 VALIDATION_ERROR"]
    J -- yes --> K["Save comment with status VISIBLE"]
    K --> L{"Reply to another author?"}
    L -- yes --> M["Create COMMENT_REPLY notification"]
    L -- no --> N["No notification"]
    M --> O(["Return 201 and show the comment"])
    N --> O
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor U as Learner / Course team
    participant P as PWA (React)
    participant C as DiscussionController
    participant S as DiscussionService
    participant A as DiscussionAccess
    participant CA as CourseApi (Course module)
    participant LA as LearningApi (Learning module)
    participant N as NotificationService
    participant DB as PostgreSQL

    U->>P: open the lesson discussion
    P->>C: GET /api/v1/lessons/{lessonId}/discussion?page=&size=
    C->>S: list(userId, isAdmin, lessonId, pageable)
    S->>A: requireLesson(lessonId)
    A->>CA: findLessons([lessonId])
    CA-->>A: lesson or nothing
    alt lesson missing
        A-->>P: 404 LESSON_NOT_FOUND
    else lesson exists
        A-->>S: LessonRef
        S->>A: requireParticipant(userId, isAdmin, courseId)
        A->>LA: isEnrolled(userId, courseId)
        A->>CA: isCourseTeamMember(courseId, userId)
        alt not a participant
            A-->>P: 403 DISCUSSION_FORBIDDEN
        else participant or Administrator
            S->>DB: visible roots, oldest first (page)
            DB-->>S: Page[Comment]
            S->>DB: visible replies of those roots, oldest first
            DB-->>S: List[Comment]
            S->>S: build CommentResponse tree (one reply level)
            S-->>C: Page[CommentResponse]
            C-->>P: 200 OK
            P-->>U: render comments and reply boxes
        end
    end

    opt user posts a comment or reply
        U->>P: write content, optionally select Reply
        P->>C: POST /api/v1/lessons/{lessonId}/discussion
        C->>S: post(userId, isAdmin, lessonId, request)
        S->>A: requireLesson + requireParticipant
        alt content invalid
            S-->>P: 400 VALIDATION_ERROR (errors.content)
        else parent invalid
            S-->>P: 400 VALIDATION_ERROR (errors.parentCommentId)
        else valid
            S->>DB: INSERT comment (VISIBLE)
            opt reply to another author
                S->>N: notifyCommentReply(reply, parent)
                N->>DB: INSERT notification when in-app is enabled
                N->>N: send email when email is enabled
            end
            S-->>C: CommentResponse
            C-->>P: 201 Created + Location
            P-->>U: show the new comment
        end
    end
```

---

## UC-INT-02: Edit or delete a comment

| Field | Value |
|---|---|
| ID | UC-INT-02 |
| Name | Edit or Delete a Comment |
| Primary actor | Author of the comment; course-team member or Administrator for moderation |
| Goal | Correct an own comment, or remove an own or inappropriate comment |
| Related FR | FR-INT-04, FR-INT-05 |
| Preconditions | The user is logged in; the comment is visible; the user is its author, or a course-team member/Administrator for deletion |
| Trigger | The user selects **Edit** or **Delete** on a comment |

**Main flow (edit)**

1. The author selects **Edit** on their comment and changes the text.
2. The client sends `PATCH /api/v1/comments/{commentId}` with `{ "content": "..." }`.
3. The system loads the comment and requires status `VISIBLE`; a missing or removed comment is
   **404 COMMENT_NOT_FOUND**.
4. The system checks that the caller is the author; otherwise **403 COMMENT_FORBIDDEN**.
5. The system validates `content` (required, at most 5 000 characters), trims it and updates the comment.
6. The system sets `edited=true` and a new `updatedAt`.
7. The system returns **200** with the updated `CommentResponse`; the page shows the edited marker.

**Main flow (delete)**

1. The user selects **Delete** and confirms.
2. The client sends `DELETE /api/v1/comments/{commentId}`.
3. The system loads the comment and requires status `VISIBLE`; a missing or already removed comment is
   **404 COMMENT_NOT_FOUND**.
4. The system checks that the caller is the author or a moderator (course-team member or Administrator).
5. The system soft-deletes the comment: status `REMOVED`, the actor and the removal time are stored.
6. If the comment is a root comment, the system also soft-deletes its visible replies.
7. If a moderator removes another author's comment, the system creates a `COMMENT_REMOVED` notification for the
   author, subject to that user's preferences (UC-INT-04).
8. The system returns **204 No Content**; the comment and its replies disappear from the discussion. The row is
   kept so reports still show an excerpt.

**Alternate and exception flows**

- 1a. The user is not logged in: **401 UNAUTHENTICATED**.
- 3a. The comment does not exist or is already removed: **404 COMMENT_NOT_FOUND**.
- 4a. The caller edits a comment they did not write: **403 COMMENT_FORBIDDEN** ("You can only edit your own
  comment").
- 4b. The caller deletes a comment without being its author, a course-team member or an Administrator:
  **403 COMMENT_FORBIDDEN**.
- 5a. The edited content is blank or longer than 5 000 characters: **400 VALIDATION_ERROR** with
  `errors.content`.
- 6a. The deleted comment is a reply: only that reply is removed; its root and the other replies stay.
- 6b. The deleted comment is a root: all of its visible replies are removed with it.
- 7a. The author deletes their own comment: no `COMMENT_REMOVED` notification is created.
- 7b. The author disabled in-app and email notifications: the comment is removed but no notification is
  delivered.
- **Any step.** A second delete of the same comment returns **404 COMMENT_NOT_FOUND** because removed comments
  are no longer visible.

**Postconditions**

- **Edit:** the comment keeps its position and author, has the new content, `edited=true` and a new
  `updatedAt`.
- **Delete:** the comment and, for a root, its replies have status `REMOVED`; they are hidden from the
  discussion. Reports and their excerpts remain readable for moderation.

**Activity diagram**

```mermaid
flowchart TD
    A(["User selects Edit or Delete on a comment"]) --> B{"Action"}
    B -- Edit --> C["PATCH /api/v1/comments/{commentId}"]
    B -- Delete --> D["DELETE /api/v1/comments/{commentId}"]
    C --> E{"Comment visible?"}
    D --> E
    E -- no --> X1["404 COMMENT_NOT_FOUND"]
    E -- yes --> F{"Edit: caller is author?"}
    F -- no --> X2["403 COMMENT_FORBIDDEN"]
    F -- yes --> G{"Delete: author, course team or Administrator?"}
    G -- no --> X2
    G -- yes --> H{"Edit or delete?"}
    H -- Edit --> I{"Content valid?"}
    I -- no --> X3["400 VALIDATION_ERROR"]
    I -- yes --> J["Update content, edited=true, updatedAt"]
    J --> K(["Return 200 updated comment"])
    H -- Delete --> L["Set status REMOVED and removal metadata"]
    L --> M{"Root comment?"}
    M -- yes --> N["Soft-delete its visible replies"]
    M -- no --> O["Keep the root"]
    N --> P{"Moderator removed another author's comment?"}
    O --> P
    P -- yes --> Q["Create COMMENT_REMOVED notification"]
    P -- no --> R["No notification"]
    Q --> S(["Return 204, comment hidden"])
    R --> S
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor U as Author / Moderator
    participant P as PWA (React)
    participant C as CommentController
    participant S as DiscussionService
    participant A as DiscussionAccess
    participant CA as CourseApi (Course module)
    participant R as CommentRemovalService
    participant N as NotificationService
    participant DB as PostgreSQL

    alt edit an own comment
        U->>P: select Edit and change the text
        P->>C: PATCH /api/v1/comments/{commentId}
        C->>S: edit(userId, commentId, request)
        S->>DB: find visible comment
        alt missing or removed
            S-->>P: 404 COMMENT_NOT_FOUND
        else not the author
            S-->>P: 403 COMMENT_FORBIDDEN
        else valid content
            S->>DB: update content, edited=true, updatedAt
            S-->>C: CommentResponse
            C-->>P: 200 OK
            P-->>U: show the edited comment
        end
    else delete a comment
        U->>P: select Delete and confirm
        P->>C: DELETE /api/v1/comments/{commentId}
        C->>S: delete(userId, isAdmin, commentId)
        S->>DB: find visible comment
        alt missing or removed
            S-->>P: 404 COMMENT_NOT_FOUND
        else not author or moderator
            S-->>P: 403 COMMENT_FORBIDDEN
        else allowed
            S->>A: isModerator(userId, isAdmin, courseId)
            A->>CA: isCourseTeamMember(courseId, userId)
            S->>R: remove(comment, actorId)
            R->>DB: status REMOVED on comment and visible replies
            opt moderator removes another author's comment
                S->>N: notifyCommentRemoved(comment, actorId, reason)
                N->>DB: INSERT notification when in-app is enabled
                N->>N: send email when email is enabled
            end
            S-->>C: no content
            C-->>P: 204 No Content
            P-->>U: hide the comment and its replies
        end
    end
```

---

## UC-INT-03: Report and moderate inappropriate content

| Field | Value |
|---|---|
| ID | UC-INT-03 |
| Name | Report and Moderate Inappropriate Content |
| Primary actor | Learner or course-team member (report); Administrator (resolve) |
| Goal | Send an inappropriate comment to the Administrators, and decide whether it stays online |
| Related FR | FR-INT-06, BR-INT-02; administrator side [UC-ADM-03](administration-use-cases.md) |
| Preconditions | The reporter is logged in and takes part in the discussion; the comment is visible. The Administrator is logged in and the report is Open |
| Trigger | The user selects **Report** on a comment, or the Administrator opens Reports |

**Main flow (report a comment)**

1. The user selects **Report** on a visible comment.
2. The user enters a reason and submits.
3. The client sends `POST /api/v1/comments/{commentId}/reports` with `{ "reason": "..." }`.
4. The system loads the comment and requires status `VISIBLE`; otherwise **404 COMMENT_NOT_FOUND**.
5. The system checks that the reporter is enrolled or in the course team (an Administrator may report as well);
   otherwise **403 DISCUSSION_FORBIDDEN**.
6. The system rejects a report of the reporter's own comment: **400 CANNOT_REPORT_OWN_COMMENT**.
7. The system rejects a second report by the same user while one is Open: **409 ALREADY_REPORTED**.
8. The system validates `reason` (required, at most 1 000 characters).
9. The system saves the report with status `OPEN`, the reporter, the reason and the creation time.
10. The system returns **201 Created** with the `ReportResponse`; the comment itself is unchanged.

**Main flow (resolve a report)**

1. The Administrator opens Reports; the client sends `GET /api/v1/admin/reports?status=OPEN&page=0&size=20`.
2. The Administration module calls `ContentModeration.findReports`; the system returns Open reports, oldest
   first, with the comment excerpt (at most 200 characters), comment id, author id, course id and lesson id.
3. The Administrator opens one report: `GET /api/v1/admin/reports/{reportId}`.
4. The Administrator selects **Remove content** or **Dismiss**, optionally with a note, and submits
   `POST /api/v1/admin/reports/{reportId}/resolution`.
5. The Administration module calls `ContentModeration.resolve(reportId, removeContent, adminId, note)`.
6. The system checks that the report exists and is still `OPEN`; otherwise **404 REPORT_NOT_FOUND** or
   **409 REPORT_ALREADY_RESOLVED**.
7. For **Remove content**, the system soft-deletes the reported comment (and its visible replies when it is a
   root) and marks the report `RESOLVED`. For **Dismiss**, the comment stays online and the report becomes
   `DISMISSED`.
8. The system creates a `REPORT_RESOLVED` notification for the reporter, subject to that user's preferences
   (UC-INT-04). A moderator removal also notifies the comment author with `COMMENT_REMOVED`.
9. The Administration module writes its audit entry and returns the resolved report.

**Alternate and exception flows**

- 1a. The reporter is not logged in: **401 UNAUTHENTICATED**.
- 4a. The comment does not exist or is already removed: **404 COMMENT_NOT_FOUND**.
- 5a. The reporter is neither enrolled nor in the course team and is not an Administrator:
  **403 DISCUSSION_FORBIDDEN**.
- 6a. The reporter wrote the comment: **400 CANNOT_REPORT_OWN_COMMENT**.
- 7a. The reporter already has an Open report for this comment: **409 ALREADY_REPORTED**.
- 8a. The reason is blank or longer than 1 000 characters: **400 VALIDATION_ERROR** with `errors.reason`.
- 2a (resolve). The status filter is not `OPEN`, `RESOLVED` or `DISMISSED`: **400 VALIDATION_ERROR** with
  `errors.status`.
- 6a (resolve). The report does not exist: **404 REPORT_NOT_FOUND**.
- 6b (resolve). Another Administrator already decided it: **409 REPORT_ALREADY_RESOLVED**.
- 7a (resolve). The comment was already removed before the resolution: the report is still closed and the
  reporter is notified; no second `COMMENT_REMOVED` notification is created.
- 8a (resolve). The reporter disabled notifications: the report is still closed and no notification is
  delivered.
- **Any step (resolve).** The Interaction module does not provide `ContentModeration`: the Administration module
  returns **503 FEATURE_NOT_READY**.

**Postconditions**

- **Report:** an Open report exists for the comment; the comment stays visible; the reporter cannot open another
  report for the same comment while it is Open.
- **Resolve:** the report is `RESOLVED` (comment removed) or `DISMISSED` (comment kept); the reporter is
  notified; an audit entry exists in the Administration module. Removed comments remain stored for the report
  history.

**Activity diagram**

```mermaid
flowchart TD
    A(["User selects Report on a comment"]) --> B["POST /api/v1/comments/{commentId}/reports"]
    B --> C{"Comment visible?"}
    C -- no --> X1["404 COMMENT_NOT_FOUND"]
    C -- yes --> D{"Participant?"}
    D -- no --> X2["403 DISCUSSION_FORBIDDEN"]
    D -- yes --> E{"Own comment?"}
    E -- yes --> X3["400 CANNOT_REPORT_OWN_COMMENT"]
    E -- no --> F{"Open report by the same user?"}
    F -- yes --> X4["409 ALREADY_REPORTED"]
    F -- no --> G{"Reason valid?"}
    G -- no --> X5["400 VALIDATION_ERROR"]
    G -- yes --> H(["Save report OPEN, return 201"])

    H -.-> I(["Administrator opens Reports"])
    I --> J["List Open reports, oldest first"]
    J --> K["Open a report and read the excerpt and reason"]
    K --> L{"Still Open?"}
    L -- no --> X6["409 REPORT_ALREADY_RESOLVED"]
    L -- yes --> M{"Violation?"}
    M -- yes --> N["Remove comment and replies, report RESOLVED"]
    M -- no --> O["Keep comment, report DISMISSED"]
    N --> P["Notify the reporter and, if removed, the author"]
    O --> P
    P --> Q["Write audit entry and return the report"]
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor U as Learner / Course team
    actor A as Administrator
    participant P as PWA (React)
    participant C as CommentController
    participant S as ReportService
    participant AC as DiscussionAccess
    participant CA as CourseApi (Course module)
    participant LA as LearningApi (Learning module)
    participant DB as PostgreSQL
    participant AD as Admin report pages
    participant M as ContentModeration (interaction module)
    participant N as NotificationService

    U->>P: select Report, enter a reason, submit
    P->>C: POST /api/v1/comments/{commentId}/reports
    C->>S: report(userId, isAdmin, commentId, request)
    S->>DB: find visible comment
    alt comment missing or removed
        S-->>P: 404 COMMENT_NOT_FOUND
    else not a participant
        S->>AC: requireParticipant(userId, isAdmin, courseId)
        AC->>LA: isEnrolled(userId, courseId)
        AC->>CA: isCourseTeamMember(courseId, userId)
        AC-->>P: 403 DISCUSSION_FORBIDDEN
    else own comment
        S-->>P: 400 CANNOT_REPORT_OWN_COMMENT
    else already reported
        S-->>P: 409 ALREADY_REPORTED
    else valid
        S->>DB: INSERT content_report (OPEN)
        S-->>C: ReportResponse
        C-->>P: 201 Created
        P-->>U: show the report confirmation
    end

    A->>AD: open Reports
    AD->>M: findReports(OPEN, page)
    M->>DB: reports with status OPEN, oldest first
    DB-->>M: Page[ContentReport]
    M-->>AD: page with comment excerpts
    A->>AD: select Remove content or Dismiss
    AD->>M: resolve(reportId, removeContent, adminId, note)
    M->>DB: find report
    alt report missing
        M-->>AD: 404 REPORT_NOT_FOUND
    else already decided
        M-->>AD: 409 REPORT_ALREADY_RESOLVED
    else remove content
        M->>DB: report RESOLVED, comment and replies REMOVED
        M->>N: notifyCommentRemoved and notifyReportResolved
        N->>DB: notifications according to preferences
        M-->>AD: resolved report
    else dismiss
        M->>DB: report DISMISSED, comment unchanged
        M->>N: notifyReportResolved
        N->>DB: notification according to preferences
        M-->>AD: dismissed report
    end
```

---

## UC-INT-04: Receive and manage notifications

| Field | Value |
|---|---|
| ID | UC-INT-04 |
| Name | Receive and Manage Notifications |
| Primary actor | Any logged-in user |
| Goal | Receive in-app and email notifications, read them, and choose which notifications to receive |
| Related FR | FR-INT-07, FR-INT-08, FR-INT-10, FR-INT-12 |
| Preconditions | The user is logged in (UC-ACC-02) |
| Trigger | A notification-worthy event occurs, the user opens the notification bell, or the user opens notification settings |

**Notification types**

| Type | Created when | Recipient | Reference |
|---|---|---|---|
| `COMMENT_REPLY` | A reply is posted to another user's root comment | Parent comment author | Reply id |
| `COMMENT_REMOVED` | A moderator removes another user's comment | Comment author | Comment id |
| `REPORT_RESOLVED` | An Administrator resolves or dismisses a report | Reporter | Report id |
| `COURSE_ANNOUNCEMENT` | The course team publishes an announcement | Every learner with an Active or Completed enrolment | Announcement id |
| `DEADLINE_REMINDER` | A deadline enters the 24-hour reminder window | Every learner with an Active or Completed enrolment | Deadline id |
| `COURSE_HIDDEN` | An Administrator hides a course | Course owner | Course id |
| `ACCOUNT_STATUS` | An Administrator changes an account status | The account owner | — |
| `COURSE_COMPLETED` | A learner completes a course | The learner | Course id |

**Main flow (receive a notification)**

1. A notification-worthy event occurs (reply, moderation, report resolution, announcement, deadline, course
   hiding, account status or course completion).
2. The system loads the recipient's notification preferences; a user without a saved row gets the defaults
   `inApp=true`, `email=true`, `deadlineReminders=true`, `courseAnnouncements=true`.
3. The system checks the switch of the event: `courseAnnouncements` for announcements and
   `deadlineReminders` for deadlines. If the switch is off, the notification is skipped.
4. If `inApp` is on, the system saves one notification row with its type, title, message, link, reference id
   and creation time. If `inApp` is off, no row is created.
5. If `email` is on, the system passes the recipient, title and message to the `EmailNotifier`. The default
   `LoggingEmailNotifier` writes them to the log; replacing the bean with a real mail adapter sends the email
   without changing this flow.
6. The notification appears in the user's list and unread count.

**Main flow (read notifications)**

1. The user opens the notification bell or page.
2. The client sends `GET /api/v1/notifications?unreadOnly=false&page=0&size=20`.
3. The system returns the user's notifications, newest first, paged; `unreadOnly=true` returns only unread
   ones.
4. The client sends `GET /api/v1/notifications/unread-count` to refresh the badge.
5. The user opens a notification; the client sends `PATCH /api/v1/notifications/{notificationId}/read`.
6. The system marks the notification read and returns it; repeating the request keeps the same read time.
7. The user may select **Mark all as read**; `POST /api/v1/notifications/read-all` marks every unread
   notification of the user and returns the number of changed rows.
8. The page updates the list and the badge.

**Main flow (change notification preferences)**

1. The user opens notification settings.
2. The client sends `GET /api/v1/notification-preferences`; the system returns the saved preferences or the
   defaults when the user has no row.
3. The user toggles `inApp`, `email`, `deadlineReminders` or `courseAnnouncements` and saves.
4. The client sends `PATCH /api/v1/notification-preferences` with only the changed fields.
5. The system keeps the current value for every absent or `null` field, creates the row when needed and saves
   the complete preference object.
6. The system returns **200** with the complete preferences; future notifications follow the new values.
   Existing notifications are not deleted or changed.

**Alternate and exception flows**

- 2a. The user has no preference row: the defaults are used; reading them does not create a row.
- 3a. The `courseAnnouncements` switch is off: no `COURSE_ANNOUNCEMENT` is created for that user, even if the
  announcement itself is published.
- 3b. The `deadlineReminders` switch is off: no `DEADLINE_REMINDER` is created for that user.
- 4a. `inApp` is off but `email` is on: only the email channel is used.
- 5a. `email` is off but `inApp` is on: only the in-app row is created.
- 5b. The email adapter fails: the in-app notification is still saved; the failure is logged. With the default
  logging adapter no message leaves the process.
- 2a (read). The user has no notification: **200** with an empty `content` list.
- 5a (read). The notification belongs to another user or does not exist: **404 NOTIFICATION_NOT_FOUND**.
- 5b (read). The notification is already read: the request is idempotent and returns **200** with the original
  `readAt`.
- 7a (read). No unread notification exists: **200** with `{ "count": 0 }`.
- 4a (preferences). A field is not a boolean: **400 VALIDATION_ERROR**.
- **Any step.** A missing or expired token returns **401 UNAUTHENTICATED**.

**Postconditions**

- **Receive:** one notification row per enabled in-app channel and/or one email message per enabled email
  channel; the event itself is not rolled back by a disabled channel.
- **Read:** the selected notifications have `readAt` set; the unread count reflects the change.
- **Preferences:** the complete preference row is stored and applies to future notifications only.

**Activity diagram**

```mermaid
flowchart TD
    A(["Notification-worthy event"]) --> B["Load user preferences or defaults"]
    B --> C{"Specific switch enabled?<br/>announcement or deadline"}
    C -- no --> Z(["Skip the notification"])
    C -- yes --> D{"inApp enabled?"}
    D -- yes --> E["Save in-app notification"]
    D -- no --> F["No in-app row"]
    E --> G{"email enabled?"}
    F --> G
    G -- yes --> H["Send through EmailNotifier<br/>(default adapter logs)"]
    G -- no --> I["No email"]
    H --> J(["Notification available in the list"])
    I --> J

    J -.-> K(["User opens notifications"])
    K --> L["GET /api/v1/notifications and unread-count"]
    L --> M{"Open one notification?"}
    M -- yes --> N["PATCH /notifications/{id}/read"]
    M -- no --> O["POST /notifications/read-all"]
    N --> P(["List and badge updated"])
    O --> P

    P -.-> Q(["User opens notification settings"])
    Q --> R["GET /notification-preferences"]
    R --> S["Toggle channels and save"]
    S --> T["PATCH /notification-preferences with changed fields"]
    T --> U["Keep null fields, save and return the complete object"]
    U --> V(["Future notifications follow the new preferences"])
```

**Sequence diagram (delivery and reading)**

```mermaid
sequenceDiagram
    actor U as User
    participant P as PWA (React)
    participant C as NotificationController
    participant S as NotificationService
    participant PR as NotificationPreferenceRepository
    participant N as NotificationRepository
    participant E as EmailNotifier
    participant DB as PostgreSQL

    Note over S,E: A reply, removal, report resolution, announcement,<br/>deadline or module event triggers delivery
    S->>PR: findById(userId)
    PR-->>S: preferences or defaults
    alt event switch off
        S-->>S: skip
    else enabled
        opt inApp
            S->>N: save notification
            N->>DB: INSERT notifications
        end
        opt email
            S->>E: send(userId, title, message)
            E->>E: log the message (default adapter)
        end
    end

    U->>P: open the notification bell
    P->>C: GET /api/v1/notifications?unreadOnly=&page=&size=
    C->>S: list(userId, unreadOnly, pageable)
    S->>N: find own notifications, newest first
    N-->>S: Page[Notification]
    S-->>C: Page[NotificationResponse]
    C-->>P: 200 OK
    P->>C: GET /api/v1/notifications/unread-count
    C->>S: unreadCount(userId)
    S-->>C: count
    C-->>P: 200 { count }
    P-->>U: render list and badge
    opt user opens one notification
        U->>P: select a notification
        P->>C: PATCH /api/v1/notifications/{notificationId}/read
        C->>S: markRead(userId, notificationId)
        alt not the owner or missing
            S-->>P: 404 NOTIFICATION_NOT_FOUND
        else own notification
            S->>N: mark read (idempotent)
            S-->>P: 200 notification
        end
    end
    opt user marks all as read
        U->>P: select Mark all as read
        P->>C: POST /api/v1/notifications/read-all
        C->>S: markAllRead(userId)
        S->>N: update unread rows
        S-->>P: 200 { count }
    end
```

**Sequence diagram (preferences)**

```mermaid
sequenceDiagram
    actor U as User
    participant P as PWA (React)
    participant C as NotificationPreferenceController
    participant S as NotificationService
    participant PR as NotificationPreferenceRepository
    participant DB as PostgreSQL

    U->>P: open notification settings
    P->>C: GET /api/v1/notification-preferences
    C->>S: getPreferences(userId)
    S->>PR: findById(userId)
    alt no saved row
        S-->>P: 200 defaults (all channels on)
    else saved row
        S-->>P: 200 saved preferences
    end
    U->>P: toggle channels and save
    P->>C: PATCH /api/v1/notification-preferences
    C->>S: updatePreferences(userId, request)
    S->>PR: findById(userId)
    alt no saved row
        S->>S: start from defaults
    end
    S->>S: null fields keep their current value
    S->>DB: upsert notification_preferences
    S-->>C: complete preferences
    C-->>P: 200 OK
    P-->>U: show the saved settings
```

---

## UC-INT-05: Publish announcements and deadline reminders

| Field | Value |
|---|---|
| ID | UC-INT-05 |
| Name | Publish Announcements and Deadline Reminders |
| Primary actor | Course-team member (instructor/owner); learners receive the notifications |
| Goal | Inform the learners of a course about an announcement, and remind them before a deadline |
| Related FR | FR-INT-11, FR-INT-09 |
| Preconditions | The user is logged in; the course exists; the user is a member of its course team |
| Trigger | The course team publishes an announcement or creates a deadline, or the hourly scan reaches a deadline |

**Main flow (publish an announcement)**

1. The course-team member opens the course management page and selects **New announcement**.
2. The member enters a title and content and submits.
3. The client sends `POST /api/v1/instructor/courses/{courseId}/announcements` with
   `{ "title": "...", "content": "..." }`.
4. The system checks that the course exists; otherwise **404 COURSE_NOT_FOUND**.
5. The system checks that the caller is a course-team member; otherwise **403 NOT_COURSE_TEAM**.
6. The system validates the body: `title` is required and at most 200 characters, `content` is required and at
   most 10 000 characters.
7. The system saves the announcement with the course, the author and the creation time.
8. The system loads every learner with an Active or Completed enrolment in batches through
   `learning.LearningApi.findCourseEnrolments`.
9. For each learner, the system delivers a `COURSE_ANNOUNCEMENT` notification when the learner's
   `courseAnnouncements` switch is on, using the in-app and email channels according to the other preferences
   (UC-INT-04).
10. The system returns **201 Created** with the announcement.
11. Enrolled learners, the course team and Administrators read the announcements through
    `GET /api/v1/courses/{courseId}/announcements`, newest first, paged. The page shows the announcement and
    the notification appears for the learners.

**Main flow (create a deadline reminder)**

1. The course-team member selects **New deadline**.
2. The member enters a title and a due date/time in the future and submits.
3. The client sends `POST /api/v1/instructor/courses/{courseId}/deadline-reminders` with
   `{ "title": "...", "dueAt": "2026-11-05T23:59:00Z" }`.
4. The system repeats the course and course-team checks of the announcement flow (steps 4 and 5).
5. The system validates `title` (required, at most 200 characters) and `dueAt` (required and after the current
   time).
6. The system saves the deadline with `remindedAt=null` and returns **201 Created**.
7. The hourly scan runs with an initial delay of 60 seconds and then every hour (configurable with
   `app.interaction.deadline-initial-delay-ms` and `app.interaction.deadline-scan-ms`).
8. The scan selects deadlines with `remindedAt=null` and `dueAt` between now and now + 24 hours, ordered by
   `dueAt`.
9. For each deadline, the system loads the Active and Completed learners and delivers a `DEADLINE_REMINDER`
   when the learner's `deadlineReminders` switch is on, using the in-app and email channels according to the
   other preferences (UC-INT-04).
10. The system sets `remindedAt` on the deadline, so the same deadline is never reminded twice.

**Alternate and exception flows**

- 1a. The user is not logged in: **401 UNAUTHENTICATED**.
- 4a. The course does not exist: **404 COURSE_NOT_FOUND**.
- 5a. The caller is not a course-team member: **403 NOT_COURSE_TEAM**.
- 6a. The title is blank or too long, or the content is blank or too long: **400 VALIDATION_ERROR** with the
  invalid fields in `errors`.
- 5a (deadline). `dueAt` is missing or not after the current time: **400 VALIDATION_ERROR** with
  `errors.dueAt`.
- 8a. The course has no Active or Completed learner: the announcement is saved, and the deadline is marked as
  reminded by the scan, but no notification is delivered.
- 9a. A learner disabled `courseAnnouncements` or `deadlineReminders`: that learner receives nothing.
- 9b. A learner disabled only `email`: the in-app notification is still created. Disabling only `inApp` leaves
  the email channel active.
- 9c. The email adapter fails: the in-app notification is still saved; the failure is logged.
- 7a (deadline). The scan runs before the deadline enters the 24-hour window: nothing is sent; a later scan
  handles it.
- 7b (deadline). The scan fails before marking a deadline: the next scan retries it. Once `remindedAt` is set,
  no duplicate reminder is sent.
- 11a (announcement list). The caller is neither enrolled nor in the course team and is not an Administrator:
  **403 DISCUSSION_FORBIDDEN**.
- 11b (announcement list). The course does not exist: **404 COURSE_NOT_FOUND**.
- **Any step.** A missing or expired token returns **401 UNAUTHENTICATED**.

**Postconditions**

- **Announcement:** the announcement exists and is visible to the course participants; each eligible learner
  with the announcement switch on has one in-app notification and/or one email message.
- **Deadline:** the deadline exists with `remindedAt=null` until the scan reaches it. After the scan, every
  eligible learner with the deadline switch on has one reminder and `remindedAt` is set.
- **Failure:** no partial announcement or deadline is saved; a failed notification channel does not remove the
  announcement, the deadline or the other channel.

**Activity diagram**

```mermaid
flowchart TD
    A(["Course team selects New announcement or New deadline"]) --> B{"Announcement or deadline?"}
    B -- Announcement --> C["POST /instructor/courses/{courseId}/announcements"]
    B -- Deadline --> D["POST /instructor/courses/{courseId}/deadline-reminders"]
    C --> E{"Course exists and caller in course team?"}
    D --> E
    E -- "course missing" --> X1["404 COURSE_NOT_FOUND"]
    E -- "not course team" --> X2["403 NOT_COURSE_TEAM"]
    E -- yes --> F{"Input valid?"}
    F -- no --> X3["400 VALIDATION_ERROR"]
    F -- yes --> G{"Announcement or deadline?"}
    G -- Announcement --> H["Save announcement"]
    H --> I["Load Active and Completed learners"]
    I --> J["Deliver COURSE_ANNOUNCEMENT per learner preferences"]
    J --> K(["Return 201 and show the announcement"])
    G -- Deadline --> L["Save deadline with remindedAt=null"]
    L --> M(["Return 201"])
    M -.-> N(["Hourly scan"])
    N --> O["Find deadlines due within 24 hours and not reminded"]
    O --> P{"Any deadline?"}
    P -- no --> Q(["Wait for the next scan"])
    P -- yes --> R["Load Active and Completed learners"]
    R --> S["Deliver DEADLINE_REMINDER per learner preferences"]
    S --> T["Set remindedAt"]
    T --> Q
```

**Sequence diagram (announcement)**

```mermaid
sequenceDiagram
    actor I as Course-team member
    actor L as Learner
    participant P as PWA (React)
    participant C as InstructorAnnouncementController
    participant CC as CourseAnnouncementController
    participant S as AnnouncementService
    participant A as DiscussionAccess
    participant CA as CourseApi (Course module)
    participant ER as EnrolmentRecipients
    participant LA as LearningApi (Learning module)
    participant N as NotificationService
    participant DB as PostgreSQL

    I->>P: create an announcement
    P->>C: POST /api/v1/instructor/courses/{courseId}/announcements
    C->>S: publish(userId, courseId, request)
    S->>A: requireCourseTeam(userId, courseId)
    A->>CA: findCourse(courseId)
    alt course missing
        A-->>P: 404 COURSE_NOT_FOUND
    else not course team
        A-->>P: 403 NOT_COURSE_TEAM
    else valid
        S->>DB: INSERT course_announcement
        S->>ER: ofCourse(courseId)
        ER->>LA: findCourseEnrolments(ACTIVE and COMPLETED)
        LA-->>ER: learner ids
        ER-->>S: recipients
        loop each learner
            S->>N: notifyCourseAnnouncement(learnerId, announcement)
            N->>DB: INSERT notification when in-app is enabled
            N->>N: send email when email is enabled
        end
        S-->>C: AnnouncementResponse
        C-->>P: 201 Created
        P-->>I: show the announcement
    end
    L->>P: open course announcements
    P->>CC: GET /api/v1/courses/{courseId}/announcements
    CC-->>P: 200 page, newest first
    P-->>L: show the announcements
```

**Sequence diagram (deadline scan)**

```mermaid
sequenceDiagram
    participant SC as Scheduled scan
    participant S as DeadlineReminderService
    participant DB as PostgreSQL
    participant ER as EnrolmentRecipients
    participant LA as LearningApi (Learning module)
    participant N as NotificationService
    participant E as EmailNotifier

    loop every hour after the initial delay
        SC->>S: sendDueSoonReminders()
        S->>DB: findByRemindedAtIsNullAndDueAtBetween(now, now + 24h)
        DB-->>S: List[DeadlineReminder]
        loop each deadline
            S->>ER: ofCourse(courseId)
            ER->>LA: Active and Completed enrolments
            LA-->>ER: learner ids
            ER-->>S: recipients
            loop each learner
                S->>N: notifyDeadline(learnerId, reminder)
                alt deadline switch on
                    opt inApp
                        N->>DB: INSERT notification
                    end
                    opt email
                        N->>E: send(userId, title, message)
                        E->>E: log the message (default adapter)
                    end
                else deadline switch off
                    N-->>S: skipped
                end
            end
            S->>DB: set remindedAt
        end
    end
```

---

## Module boundaries and events

| Contract or event | Used by | Purpose |
|---|---|---|
| `course.CourseApi.findLessons` | `DiscussionAccess` | Resolve a lesson and its course. |
| `course.CourseApi.findCourse` | `DiscussionAccess`, `AnnouncementService` | Check that a course exists. |
| `course.CourseApi.isCourseTeamMember` | `DiscussionAccess` | Allow the course team to moderate, announce and set deadlines. |
| `learning.LearningApi.isEnrolled` | `DiscussionAccess` | Allow enrolled learners into a discussion. |
| `learning.LearningApi.findCourseEnrolments` | `EnrolmentRecipients` | Collect Active and Completed learners for announcements and deadlines. |
| `shared.contract.ContentModeration` | Administration module | List reports and resolve them with `REMOVE_CONTENT` or `DISMISS`. |
| `AdminEvents.CourseHiddenByAdmin` | `InteractionEventListener` | Create `COURSE_HIDDEN` for the course owner. |
| `AdminEvents.AccountStatusChanged` | `InteractionEventListener` | Create `ACCOUNT_STATUS` for the account owner. |
| `LearningEvents.CourseCompleted` | `InteractionEventListener` | Create `COURSE_COMPLETED` for the learner. |

The interaction module stores only UUID references to users, courses and lessons. It does not declare foreign keys
to tables owned by other modules (CON-10). The email channel is the `EmailNotifier` interface; the default
`LoggingEmailNotifier` is the only adapter that needs replacing when a mail provider is available.

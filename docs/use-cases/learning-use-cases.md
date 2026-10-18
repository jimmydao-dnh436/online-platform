# Use Cases — Learning Module and Offline Progress

Module: `learning` · Use cases: UC-LRN-01 to UC-LRN-06, UC-OFF-04, UC-OFF-06 · Owners: Nhân, Phúc · Version 0.2 (2026-10-18)

Format follows SRS section 8 (UC-ACC-01). Every use case has a sequence diagram and an activity diagram.
Endpoints are specified in [docs/api/learning-api.md](../api/learning-api.md). Business rules (BR-…) and
open questions (OQ-…) refer to the SRS.

| UC | Name | Priority of its FRs | Status |
|---|---|---|---|
| UC-LRN-01 | Enrol in or leave a course | Must | Specified, implemented |
| UC-LRN-02 | View My Courses | Must | Specified, implemented |
| UC-LRN-03 | Study a lesson | Must | Specified, implemented |
| UC-LRN-04 | Save and resume position | Must | Specified, implemented |
| UC-LRN-05 | Complete lessons and track progress | Must (FR-LRN-10, 13 Could) | Specified, implemented |
| UC-LRN-06 | View learners' progress | Could | Specified, implemented |
| UC-OFF-04 | Record progress offline | Must | Specified (client side to build) |
| UC-OFF-06 | Synchronise offline work | Must (FR-OFF-11 Could) | Specified, server side implemented |

Decisions taken from the SRS defaults (change them in the SRS first if the team decides otherwise):

- OQ-02 (lesson locking): **no locking**, the order is only shown. Locking can be switched on with
  `app.learning.sequential-unlock=true` without changing code.
- OQ-04: a learner keeps studying a course that becomes Hidden; it only leaves the catalogue.
- OQ-05: leaving keeps the progress; enrolling again restores it.
- OQ-14 / BR-OFF-02: offline positions — the furthest position wins; a completed lesson stays completed.
- BR-LRN-02: a video is completed automatically at 90 % watched; a document at 90 % read.
- Not in the SRS yet (proposed): an Administrator account and the course team of a course cannot enrol in it;
  a completed course cannot be left.

---

## UC-LRN-01: Enrol in or Leave a Course

| Field | Value |
|---|---|
| ID | UC-LRN-01 |
| Name | Enrol in or Leave a Course |
| Primary actor | Learner (any logged-in user who is not an Administrator and not in the course team) |
| Goal | Start studying a course, or stop studying it |
| Related FR | FR-LRN-01, FR-LRN-02 |
| Related US | US-08 |
| Preconditions | The user is logged in (UC-ACC-02) and has opened the course detail page (UC-CRS-02) |
| Trigger | The user selects **Enrol** or **Leave course** |

**Main flow (enrol)**

1. The user selects Enrol on the course detail page.
2. The system checks that the user is not an Administrator and not a member of the course team.
3. The system checks that the course exists and is Published (BR-CRS-01).
4. The system checks that the user is not already enrolled.
5. The system creates the enrolment with status Active and progress 0 %.
6. The system returns 201 and the page shows **Start learning**.

**Main flow (leave)**

1. The learner selects Leave course and confirms.
2. The system marks the enrolment as Dropped and keeps the lesson progress (OQ-05).
3. The system returns 204; the course disappears from My Courses.

**Alternate and exception flows**

- 2a. The user is an Administrator or in the course team: 403 `ENROLMENT_FORBIDDEN`.
- 3a. The course does not exist: 404 `COURSE_NOT_FOUND`.
- 3b. The course is Draft, Hidden or Archived: 409 `COURSE_NOT_PUBLISHED`.
- 4a. The user is already enrolled (Active or Completed): 409 `ALREADY_ENROLLED`.
- 4b. The user had left the course: the same enrolment becomes Active again with its progress; 200.
- 4c. Two enrol requests arrive at the same time: one succeeds, the other receives 409 `ALREADY_ENROLLED`.
- Leave 2a. The user is not enrolled: 404 `ENROLMENT_NOT_FOUND`.
- Leave 2b. The course is completed: 409 `ENROLMENT_COMPLETED`.

**Postconditions**

- Enrolled: the course is in My Courses and its lessons can be opened (UC-LRN-03).
- Left: lessons can no longer be opened; the progress is kept for a later enrolment.

**Sequence diagram (enrol)**

```mermaid
sequenceDiagram
    actor L as Learner
    participant P as PWA (React)
    participant C as EnrolmentController
    participant S as EnrolmentService
    participant CA as CourseApi (Course module)
    participant DB as PostgreSQL
    L->>P: select Enrol
    P->>C: POST /api/v1/learning/courses/{courseId}/enrolment
    C->>S: enrol(userId, isAdmin, courseId)
    alt user is an Administrator
        S-->>P: 403 ENROLMENT_FORBIDDEN
    end
    S->>CA: findCourse(courseId)
    CA-->>S: course or nothing
    alt course missing
        S-->>P: 404 COURSE_NOT_FOUND
    else course not Published
        S-->>P: 409 COURSE_NOT_PUBLISHED
    end
    S->>CA: isCourseTeamMember(courseId, userId)
    alt member of the course team
        S-->>P: 403 ENROLMENT_FORBIDDEN
    end
    S->>DB: find enrolment (user, course)
    alt Active or Completed enrolment exists
        S-->>P: 409 ALREADY_ENROLLED
    else Dropped enrolment exists
        S->>DB: set Active again, recalculate progress
        S-->>P: 200 enrolment
    else none
        S->>CA: findOrderedLessons(courseId)
        S->>DB: INSERT enrolments (Active, 0 %)
        S-->>P: 201 enrolment
    end
    P-->>L: show Start learning
```

**Activity diagram**

```mermaid
flowchart TD
    A(["User selects Enrol"]) --> B{"Administrator or course team?"}
    B -- yes --> X1["403 ENROLMENT_FORBIDDEN"]
    B -- no --> C{"Course exists and is Published?"}
    C -- "does not exist" --> X2["404 COURSE_NOT_FOUND"]
    C -- "not Published" --> X3["409 COURSE_NOT_PUBLISHED"]
    C -- yes --> D{"Existing enrolment?"}
    D -- "Active or Completed" --> X4["409 ALREADY_ENROLLED"]
    D -- Dropped --> E["Set Active again and restore progress"]
    D -- none --> F["Create Active enrolment with 0 %"]
    E --> G(["Course appears in My Courses"])
    F --> G
```

---

## UC-LRN-02: View My Courses

| Field | Value |
|---|---|
| ID | UC-LRN-02 |
| Name | View My Courses |
| Primary actor | Learner |
| Goal | See the courses being studied and the completed ones, and continue one |
| Related FR | FR-LRN-03 |
| Related US | US-08 |
| Preconditions | The user is logged in |
| Trigger | The user opens My Courses |

**Main flow**

1. The user opens My Courses; the **In progress** tab is selected.
2. The system returns the user's Active enrolments, the most recently studied first, 20 per page.
3. Each card shows the course title, image, owner, progress percentage, last lesson studied and **Continue**.
4. The user may switch to the **Completed** tab; the system returns the Completed enrolments.
5. The user selects Continue, which starts UC-LRN-04 (resume).

**Alternate and exception flows**

- 2a. The user has no course in the tab: an empty state links to the catalogue (UC-CRS-01).
- 2b. The status filter is not Active or Completed: 400 `VALIDATION_ERROR`.
- 2c. The device is offline: the PWA shows the list it saved last time (offline mode `read`).

**Postconditions**

- Nothing is changed.

**Sequence diagram**

```mermaid
sequenceDiagram
    actor L as Learner
    participant P as PWA (React)
    participant C as EnrolmentController
    participant S as EnrolmentService
    participant DB as PostgreSQL
    participant CA as CourseApi (Course module)
    L->>P: open My Courses
    P->>C: GET /api/v1/learning/my-courses?status=ACTIVE&page=0&size=20
    C->>S: myCourses(userId, ACTIVE, page)
    S->>DB: enrolments of the user, most recently studied first
    DB-->>S: page of enrolments
    S->>CA: findCourses(courseIds) and findLessons(lastLessonIds)
    CA-->>S: titles, images, owners, lesson titles
    S-->>P: 200 page of course cards
    P->>P: save the list for offline use
    P-->>L: show cards with progress and Continue
```

**Activity diagram**

```mermaid
flowchart TD
    A(["User opens My Courses"]) --> B{"Online?"}
    B -- no --> C["Show the list saved last time"]
    B -- yes --> D["Request the selected tab: In progress or Completed"]
    D --> E{"Any course?"}
    E -- no --> F["Show empty state with a link to the catalogue"]
    E -- yes --> G["Show cards with progress and last lesson"]
    G --> H{"User selects Continue?"}
    H -- yes --> I(["Resume the course: UC-LRN-04"])
    H -- no --> J(["Stay on the page"])
```

---

## UC-LRN-03: Study a Lesson

| Field | Value |
|---|---|
| ID | UC-LRN-03 |
| Name | Study a Lesson |
| Primary actor | Learner |
| Goal | Open the lessons of a course in the instructor's order and use their materials |
| Related FR | FR-LRN-04, FR-LRN-05, FR-LRN-11 |
| Related US | US-08 |
| Preconditions | The learner has an Active or Completed enrolment in the course (UC-LRN-01) |
| Trigger | The learner opens the course player or selects a lesson in its outline |

**Main flow**

1. The learner opens the course player.
2. The system returns the outline: chapters and lessons in the instructor's order, each with its state
   (Completed, In progress, Not started) and the course progress.
3. The learner selects a lesson.
4. The system checks that the lesson belongs to the course and returns its saved position and the previous and
   next lessons.
5. The PWA loads the lesson's materials (video or document) from the Course module and shows them.
6. The learner uses Previous / Next to move through the course in order.

**Alternate and exception flows**

- 2a. The user is not enrolled or has left the course: 403 `NOT_ENROLLED` (FR-LRN-11).
- 4a. The lesson is not in this course (for example it was removed): 404 `LESSON_NOT_FOUND`.
- 4b. Only when lesson locking is switched on (OQ-02): an earlier lesson is not completed: 403 `LESSON_LOCKED`
  with `nextRequiredLessonId`; the PWA opens that lesson instead.
- 4c. The course was hidden by its team or an Administrator: the learner can still study it (OQ-04).
- 5a. The device is offline and the lesson was downloaded: UC-OFF-03 (Tây, Minh) shows it from the device.

**Postconditions**

- Nothing is stored by opening a lesson; the player then saves the position (UC-LRN-04).

**Sequence diagram**

```mermaid
sequenceDiagram
    actor L as Learner
    participant P as PWA (React)
    participant C as StudyController
    participant S as StudyService
    participant DB as PostgreSQL
    participant CA as CourseApi (Course module)
    L->>P: open the course player
    P->>C: GET /api/v1/learning/courses/{courseId}/outline
    C->>S: outline(userId, courseId)
    S->>DB: enrolment of the user
    alt not enrolled or left
        S-->>P: 403 NOT_ENROLLED
    end
    S->>CA: findOrderedLessons(courseId)
    S->>DB: lesson progress of the enrolment
    S-->>P: 200 chapters, lessons with state, progress
    L->>P: select a lesson
    P->>C: GET /api/v1/learning/courses/{courseId}/lessons/{lessonId}
    C->>S: openLesson(userId, courseId, lessonId)
    alt lesson not in the course
        S-->>P: 404 LESSON_NOT_FOUND
    else locking on and an earlier lesson not completed
        S-->>P: 403 LESSON_LOCKED
    end
    S-->>P: 200 saved position, previous and next lesson
    P->>CA: GET the lesson materials (Course module REST API)
    P-->>L: show the lesson at the saved position
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Learner opens the course player"]) --> B{"Enrolled and not left?"}
    B -- no --> X1["403 NOT_ENROLLED: show Enrol button"]
    B -- yes --> C["Show outline with lesson states and progress"]
    C --> D["Learner selects a lesson"]
    D --> E{"Lesson in the course?"}
    E -- no --> X2["404 LESSON_NOT_FOUND: refresh outline"]
    E -- yes --> F{"Locking on and an earlier lesson not completed?"}
    F -- yes --> X3["403 LESSON_LOCKED: open the required lesson"]
    F -- no --> G["Load materials and seek to the saved position"]
    G --> H(["Learner studies; Previous and Next follow the order"])
```

---

## UC-LRN-04: Save and Resume Position

| Field | Value |
|---|---|
| ID | UC-LRN-04 |
| Name | Save and Resume Position |
| Primary actor | Learner (the player saves on the learner's behalf) |
| Goal | Continue a lesson and a course exactly where the learner stopped |
| Related FR | FR-LRN-06, FR-LRN-07 |
| Related US | US-09 |
| Preconditions | The learner is enrolled and has a lesson open (UC-LRN-03) |
| Trigger | The lesson opens, 15 seconds pass while studying, the learner pauses or leaves the lesson; or the learner selects Continue |

**Main flow (save)**

1. The player sends the position: seconds for a video, a percentage (0–100) for a document or text, and the
   time the learner was there.
2. The system checks the enrolment and the lesson.
3. The system keeps the newest position by time and the furthest point ever reached.
4. The system records the lesson as the last lesson studied.
5. If a video or document reaches 90 %, the system completes the lesson (UC-LRN-05).
6. The system returns the stored position and the course progress.

**Main flow (resume)**

1. The learner selects Continue on a My Courses card.
2. The system returns the last lesson studied and its saved position.
3. The PWA opens that lesson and seeks to the position.

**Alternate and exception flows**

- Save 1a. Neither seconds nor percentage is sent: 400 `VALIDATION_ERROR`.
- Save 3a. The update is older than the stored one (for example a delayed request): the stored position is kept,
  the furthest point still grows, and the response says `applied: false`.
- Save 3b. The device clock is ahead of the server: the server time is used (BR-OFF-04).
- Save 3c. A video position beyond the video length is cut to the length.
- Save 1b. The device is offline: the position is queued instead (UC-OFF-04).
- Resume 2a. The learner never opened a lesson: the first lesson not completed, reason `NOT_STARTED`.
- Resume 2b. The last lesson was removed from the course: the first lesson not completed, reason `LAST_LESSON_REMOVED`.
- Resume 2c. The course is completed: the first lesson, for review, reason `COURSE_COMPLETED`.

**Postconditions**

- The position and the last lesson studied are stored; reopening the lesson starts there (AT-02).

**Sequence diagram**

```mermaid
sequenceDiagram
    actor L as Learner
    participant P as PWA player
    participant C as StudyController
    participant S as StudyService
    participant DB as PostgreSQL
    loop on open, every 15 s, on pause and on leave
        P->>C: PUT /api/v1/learning/courses/{courseId}/lessons/{lessonId}/position
        C->>S: savePosition(userId, courseId, lessonId, position, LATEST)
        S->>DB: enrolment, lesson progress
        alt older than the stored position
            S->>DB: only grow the furthest point
            S-->>P: 200 applied false
        else newer
            S->>DB: store position and last lesson studied
            opt video or document reached 90 %
                S->>DB: complete the lesson, recalculate progress
            end
            S-->>P: 200 applied true, course progress
        end
    end
    L->>P: select Continue (later)
    P->>C: GET /api/v1/learning/courses/{courseId}/resume
    C->>S: resume(userId, courseId)
    S-->>P: 200 lessonId, position, reason
    P-->>L: open the lesson at the position
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Player has a new position"]) --> B{"Online?"}
    B -- no --> Q["Queue SAVE_POSITION: UC-OFF-04"]
    B -- yes --> C["Send position with the time it was recorded"]
    C --> D{"Newer than the stored position?"}
    D -- no --> E["Keep stored position, grow furthest point"]
    D -- yes --> F["Store position and last lesson studied"]
    F --> G{"Video or document at 90 % or more?"}
    G -- yes --> H["Complete the lesson: UC-LRN-05"]
    G -- no --> I(["Position saved"])
    E --> I
    H --> I
```

---

## UC-LRN-05: Complete Lessons and Track Progress

| Field | Value |
|---|---|
| ID | UC-LRN-05 |
| Name | Complete Lessons and Track Progress |
| Primary actor | Learner; System (automatic completion) |
| Goal | Mark lessons as completed and see the course progress and completion |
| Related FR | FR-LRN-08, FR-LRN-09, FR-LRN-10 (Could), FR-LRN-13 (Could) |
| Related US | US-09 |
| Preconditions | The learner is enrolled and has the lesson open |
| Trigger | The learner selects **Mark as completed**, or a video / document reaches 90 % (BR-LRN-02) |

**Main flow**

1. The learner selects Mark as completed (text or document), or the player reports 90 % (video or document).
2. The system marks the lesson as Completed with the time.
3. The system recalculates the progress: completed lessons divided by the lessons of the course, rounded down
   (BR-LRN-01).
4. When every lesson is completed, the system marks the enrolment as Completed (FR-LRN-10).
5. The system returns the progress and the next lesson; the outline shows a check mark.

**Alternate and exception flows**

- 1a. A video watched less than 90 % is marked manually: 422 `COMPLETION_THRESHOLD_NOT_MET`.
- 2a. The lesson is already completed: nothing changes and the same answer is returned (safe to repeat, NFR-REL-05).
- 3a. The instructor added or removed lessons (FR-LRN-13): progress is calculated from the lessons the course has
  now; completions of removed lessons are ignored; a completed course stays completed.
- 1b. The device is offline: the completion is queued (UC-OFF-04).

**Postconditions**

- The lesson is Completed and the progress percentage is up to date (AT-03).
- Events `LessonCompleted` and, at the end, `CourseCompleted` are published for other modules.

**Sequence diagram**

```mermaid
sequenceDiagram
    actor L as Learner
    participant P as PWA (React)
    participant C as StudyController
    participant S as StudyService
    participant DB as PostgreSQL
    L->>P: select Mark as completed
    P->>C: POST /api/v1/learning/courses/{courseId}/lessons/{lessonId}/complete
    C->>S: complete(userId, courseId, lessonId)
    S->>DB: enrolment, lessons progress
    alt video watched less than 90 %
        S-->>P: 422 COMPLETION_THRESHOLD_NOT_MET
    else already completed
        S-->>P: 200 same progress
    else
        S->>DB: lesson progress = Completed
        S->>S: progress = completed / lessons, rounded down
        opt every lesson completed
            S->>DB: enrolment = Completed
        end
        S-->>P: 200 progress and next lesson
    end
    P-->>L: check mark and new percentage
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Mark as completed, or 90 % reached"]) --> B{"Already completed?"}
    B -- yes --> R(["Return the same progress"])
    B -- no --> C{"Video below 90 %?"}
    C -- yes --> X["422 COMPLETION_THRESHOLD_NOT_MET"]
    C -- no --> D["Mark lesson Completed"]
    D --> E["Progress = completed / lessons, rounded down"]
    E --> F{"All lessons completed?"}
    F -- yes --> G["Enrolment Completed"]
    F -- no --> H(["Show progress and next lesson"])
    G --> H
```

---

## UC-LRN-06: View Learners' Progress

| Field | Value |
|---|---|
| ID | UC-LRN-06 |
| Name | View Learners' Progress |
| Primary actor | Instructor (member of the course team) |
| Goal | See who studies the course and how far each learner is |
| Related FR | FR-LRN-12 (Could) |
| Related US | – |
| Preconditions | The user is in the team of the course (BR-CRS-03) |
| Trigger | The instructor opens the Learners tab of the course |

**Main flow**

1. The instructor opens the Learners tab.
2. The system checks that the course exists and that the user is in its team.
3. The system returns the learners, the most recently active first, 20 per page, with status, progress and dates.
4. The instructor may filter by status (Active, Completed, Dropped).

**Alternate and exception flows**

- 2a. The course does not exist: 404 `COURSE_NOT_FOUND`.
- 2b. The user is not in the course team: 403 `NOT_COURSE_TEAM`.

**Postconditions**

- Nothing is changed.

**Sequence diagram**

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as PWA (React)
    participant C as CourseLearnersController
    participant S as CourseLearnersService
    participant CA as CourseApi (Course module)
    participant DB as PostgreSQL
    I->>P: open the Learners tab
    P->>C: GET /api/v1/learning/courses/{courseId}/learners?status=&page=
    C->>S: learners(userId, courseId, status, page)
    S->>CA: findCourse(courseId), isCourseTeamMember(courseId, userId)
    alt not in the course team
        S-->>P: 403 NOT_COURSE_TEAM
    end
    S->>DB: enrolments of the course
    S-->>P: 200 page of learners with progress
    P-->>I: table of learners
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Instructor opens the Learners tab"]) --> B{"Course exists?"}
    B -- no --> X1["404 COURSE_NOT_FOUND"]
    B -- yes --> C{"User in the course team?"}
    C -- no --> X2["403 NOT_COURSE_TEAM"]
    C -- yes --> D["List learners with status and progress"]
    D --> E{"Filter by status?"}
    E -- yes --> D
    E -- no --> F(["Done"])
```

---

## UC-OFF-04: Record Progress Offline

| Field | Value |
|---|---|
| ID | UC-OFF-04 |
| Name | Record Progress Offline |
| Primary actor | Learner (the PWA records on the learner's behalf) |
| Goal | Keep every position and completion made without a network so that nothing is lost |
| Related FR | FR-OFF-07 |
| Related US | US-17 |
| Preconditions | The lesson was downloaded (UC-OFF-02) and the learner was logged in before going offline (UC-OFF-07) |
| Trigger | The learner studies or completes a lesson while the device has no connection |

**Main flow**

1. The PWA detects that the device is offline and shows the offline indicator (FR-OFF-06).
2. The learner studies a downloaded lesson (UC-OFF-03).
3. For each position or completion, the PWA creates an operation: a new `operationId` (UUID), the type
   (`SAVE_POSITION` or `COMPLETE_LESSON`), the course and lesson ids, the position, the time it happened and the
   user id.
4. The PWA stores the operation in the IndexedDB queue with state **Pending** (SRS 9.5).
5. The PWA updates the screen at once: the position, the check mark and the progress shown are calculated on the
   device.
6. When the connection returns, UC-OFF-06 starts.

**Alternate and exception flows**

- 3a. Several positions for the same lesson: the PWA may keep only the furthest one before sending (BR-OFF-02).
- 3b. A video below 90 % cannot be marked as completed offline either; the button stays disabled.
- 4a. The device is restarted: the queue is in IndexedDB and survives (AT-08).
- 4b. Another user logs in on the device: the queue belongs to its user only (NFR-PWA-10, UC-OFF-07).

**Postconditions**

- Every offline action is stored once in the queue with a unique id, waiting for synchronisation.

**Sequence diagram**

```mermaid
sequenceDiagram
    actor L as Learner
    participant P as PWA page
    participant Q as IndexedDB queue
    L->>P: study a downloaded lesson (offline)
    P->>P: show offline indicator
    loop each position or completion
        P->>P: create operationId and recordedAt
        P->>Q: put operation, state Pending
        P-->>L: update position, check mark and progress on screen
    end
    Note over P,Q: the queue survives closing the app and restarting the device
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Learner acts while offline"]) --> B{"Completion of a video below 90 %?"}
    B -- yes --> X["Button disabled: nothing recorded"]
    B -- no --> C["Create operation with a new id and the time"]
    C --> D["Store in the IndexedDB queue as Pending"]
    D --> E["Update the screen from local data"]
    E --> F{"Connection back?"}
    F -- no --> A
    F -- yes --> G(["Synchronise: UC-OFF-06"])
```

---

## UC-OFF-06: Synchronise Offline Work

| Field | Value |
|---|---|
| ID | UC-OFF-06 |
| Name | Synchronise Offline Work |
| Primary actor | Learner; System (the PWA starts it by itself) |
| Goal | Apply the offline queue on the server exactly once and show the result |
| Related FR | FR-OFF-09, FR-OFF-10, FR-OFF-11 (Could), FR-OFF-12 |
| Related US | US-17 |
| Preconditions | The queue holds Pending or Failed operations (UC-OFF-04) |
| Trigger | The connection returns, the app starts with a non-empty queue, or the learner selects **Retry** |

**Main flow**

1. The PWA marks up to 100 queued operations as **Syncing**.
2. If the access token has expired, the PWA refreshes it first (auth-api.md, section 6, note 5).
3. The PWA sends them in one request `POST /api/v1/learning/sync`.
4. The system orders the operations by the time they happened (BR-OFF-04).
5. For each operation, the system skips it if its id was already applied (FR-OFF-12), otherwise applies it in its
   own transaction: positions keep the furthest (BR-OFF-02), completions are never reverted.
6. The system returns one result per operation, in the order sent, and the new progress of each course touched.
7. The PWA marks `APPLIED`, `DUPLICATE` and `IGNORED` as **Synced** and removes them from the queue, marks
   `REJECTED` as **Rejected** and tells the learner why, and refreshes the progress shown.
8. If operations remain, the PWA repeats from step 1.

**Alternate and exception flows**

- 3a. The network fails or the server answers 5xx: the operations become **Failed** and are retried after 1, 2,
  4, … seconds, at most 60 (FR-OFF-10); the learner can also select Retry.
- 3b. 401: the PWA refreshes the token once and retries; if the refresh fails, the queue is kept and the learner
  is asked to log in again.
- 5a. An operation breaks a rule (for example the learner left the course: `NOT_ENROLLED`, or a video below 90 %:
  `COMPLETION_THRESHOLD_NOT_MET`): that operation is `REJECTED`, the others are still applied.
- 5b. The same operation is sent twice (lost answer, two tabs): the second answers `DUPLICATE` and changes nothing.
- 5c. Another device stored a further position: the offline position is `IGNORED` (furthest wins).
- 3c. More than 100 operations: sent in several requests; one request with more than 100 gets 400 `SYNC_BATCH_TOO_LARGE`.

**Postconditions**

- Each operation has taken effect at most once; the progress on the server matches the device (AT-08).

**Sequence diagram**

```mermaid
sequenceDiagram
    participant Q as IndexedDB queue
    participant W as PWA sync worker
    participant C as SyncController
    participant S as OfflineSyncService
    participant ST as StudyService
    participant DB as PostgreSQL
    W->>Q: take up to 100 operations, mark Syncing
    W->>C: POST /api/v1/learning/sync
    C->>S: sync(userId, operations)
    S->>S: order by recordedAt
    loop each operation
        S->>DB: operation id already applied?
        alt yes
            S->>S: result DUPLICATE
        else no
            S->>ST: savePosition (FURTHEST) or complete
            ST->>DB: apply in its own transaction
            ST-->>S: applied, ignored or rule error
            S->>DB: INSERT sync_operations (id, result)
        end
    end
    S-->>W: 200 results in the order sent, progress per course
    W->>Q: remove Synced, keep Rejected with the reason
    alt network error or 5xx
        W->>Q: mark Failed, retry after 1, 2, 4 ... 60 s
    end
```

**Activity diagram**

```mermaid
flowchart TD
    A(["Connection back or app start with a queue"]) --> B["Take up to 100 Pending or Failed operations"]
    B --> C{"Access token valid?"}
    C -- no --> D["Refresh the token"]
    D --> E
    C -- yes --> E["Send the operations"]
    E --> F{"Answer received?"}
    F -- no --> G["Mark Failed and wait 1, 2, 4 ... 60 s"]
    G --> B
    F -- yes --> H["For each result"]
    H --> I{"Status"}
    I -- "APPLIED, DUPLICATE, IGNORED" --> J["Mark Synced and remove"]
    I -- REJECTED --> K["Mark Rejected and show the reason"]
    J --> L{"More in the queue?"}
    K --> L
    L -- yes --> B
    L -- no --> M(["Local view matches the server"])
```

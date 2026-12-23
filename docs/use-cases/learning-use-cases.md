# Use Cases — Learning and Offline Progress

> **Status of the browser side.** This 2026-10-31 specification describes PWA caching, an IndexedDB queue and reconnect behaviour. As of 12 December 2026 the frontend implements a first version: an installable PWA shell (`public/sw.js`, manifest), an IndexedDB layer (`frontend/src/services/offlineLearning.ts`) that caches outlines, lessons, assessment lists and practice packages, queues lesson position and completion for `/learning/sync`, and queues finished practice attempts for `/offline/sync`. Details such as retry timing, the 15-second autosave interval and conflict screens remain design intent unless the source shows them. See the [API reference](../api/API_REFERENCE.md) and [advanced evaluation](../final/ADVANCED_EVALUATION.md) for what is demonstrable.

Module: `learning` · Use cases: UC-LRN-01 to UC-LRN-06, UC-OFF-04, UC-OFF-06 · Version 0.6 (2026-12-12, aligned with the current source)

Every use case has one activity diagram and one sequence diagram.
Endpoints are specified in [API_REFERENCE.md](../api/API_REFERENCE.md) (modules learning and offline); the tables are in [learning-data-model.md](../data-model/learning-data-model.md).
Requirement codes (FR-…, BR-…, OQ-…, NFR-…, US-…, CON-…) refer to the SRS version 0.4 of 2026-10-17 (`SRS.md`); SRS 1.1-draft does not use these codes yet.

| UC | Name | Priority of its FRs | Status |
|---|---|---|---|
| UC-LRN-01 | Enrol in or leave a course | Must | Specified |
| UC-LRN-02 | View My Courses | Must | Specified |
| UC-LRN-03 | Study a lesson | Must | Specified |
| UC-LRN-04 | Save and resume position | Must | Specified |
| UC-LRN-05 | Complete lessons and track progress | Must (FR-LRN-10, 13 Could) | Specified |
| UC-LRN-06 | View learners' progress | Could | Specified |
| UC-OFF-04 | Record progress offline | Must | Specified |
| UC-OFF-06 | Synchronise offline work | Must (FR-OFF-11 Could) | Specified |

**How to read the activity diagrams.** ● is the start and ◉ an end; every error branch ends at its own ◉. Conditions are written `[..]` on the arrows leaving a ◇ and exclude each other. Instead of swimlanes, each action starts with who performs it, and its fill shows the same: white = Learner or Instructor, blue = PWA, grey = Server.

**Use case diagram**

```mermaid
flowchart LR
    classDef actor fill:#fff,stroke:#333,color:#1d2733
    classDef uc fill:#f4f4f4,stroke:#333,color:#1d2733
    Learner["«actor»<br/><b>Learner</b>"]:::actor
    Instructor["«actor»<br/><b>Instructor</b><br/>(course team)"]:::actor
    subgraph SYS["Online learning platform – Learning module"]
        U1(["UC-LRN-01<br/>Enrol in or leave a course"]):::uc
        U2(["UC-LRN-02<br/>View My Courses"]):::uc
        U3(["UC-LRN-03<br/>Study a lesson"]):::uc
        U4(["UC-LRN-04<br/>Save and resume position<br/>―――――<br/>extension point: device offline"]):::uc
        U5(["UC-LRN-05<br/>Complete lessons and track progress<br/>―――――<br/>extension point: device offline"]):::uc
        O4(["UC-OFF-04<br/>Record progress offline"]):::uc
        O6(["UC-OFF-06<br/>Synchronise offline work"]):::uc
        U6(["UC-LRN-06<br/>View learners' progress"]):::uc
    end
    Learner --- U1
    Learner --- U2
    Learner --- U3
    Learner --- U4
    Learner --- U5
    Learner --- O6
    Instructor --- U6
    U4 ~~~ O4
    O4 -.->|"«extend»<br/>[device offline]"| U4
    O4 -.->|"«extend»<br/>[device offline]"| U5
```

**Decisions taken from the SRS defaults** (change them in the SRS first if the team decides otherwise)

- OQ-02 (lesson locking): **no locking**, the order is only shown. Locking can be switched on with `app.learning.sequential-unlock=true` without changing code.
- OQ-04: **changed in the implementation.** A course that is not Published (Hidden, or back to Draft) stays in the learner's list and its outline, progress, resume and learners endpoints still answer, but opening a lesson, saving a position, completing a lesson and syncing answer **403** `COURSE_NOT_AVAILABLE` until the course is Published again.
- OQ-05: leaving keeps the progress; enrolling again restores it.
- OQ-14 / BR-OFF-02: offline positions — the furthest position wins; a completed lesson stays completed.
- BR-LRN-01: progress is calculated from the course's current lessons each time it is read; it is not stored.
- BR-LRN-02: a video is completed automatically at 90 % watched; a document or a slide deck at 90 % read; a text lesson is never completed automatically. The threshold is configurable (`app.learning.completion-threshold-percent`, default 90). A video whose duration is unknown or zero counts as having reached the threshold.
- Not in the SRS yet (proposed, implemented): an Administrator account and the course team of a course cannot enrol in it; a course in a PRIVATE category takes no new enrolment (learners already enrolled keep their access); a completed course cannot be left; a video watched less than the threshold cannot be marked as completed.
- Access to study endpoints needs an Active or Completed enrolment and, for the STUDENT course role, the permission `learning:study` (otherwise 403 `STUDY_FORBIDDEN`). Enrol and leave need the authority `enrolment:self` (otherwise 403 `ACCESS_DENIED`).

**Implemented but without a use case here:** the offline practice endpoints of the `offline` module, `GET /api/v1/offline/practice-packages/{assessmentId}` (PRACTICE assessments of a published course only, with correct answers; `GRADED` gives 403 `OFFLINE_GRADED_DOWNLOAD_FORBIDDEN`, an unpublished course 403 `COURSE_NOT_AVAILABLE`) and `POST /api/v1/offline/sync` (up to 100 practice attempts, each answered `APPLIED`, `DUPLICATE` or `REJECTED` with its own code; the client score is validated but never stored as a grade). Both answer 403 `ACCOUNT_LOCKED` for a locked account. See API_REFERENCE.md.

---

## UC-LRN-01: Enrol in or leave a course

| Field | Value |
|---|---|
| ID | UC-LRN-01 |
| Name | Enrol in or Leave a Course |
| Primary actor | Learner (any logged-in user holding `enrolment:self` who is not an Administrator and not in the course team) |
| Goal | Start studying a course, or stop studying it |
| Related FR | FR-LRN-01, FR-LRN-02 |
| Related US | US-08 |
| Preconditions | The user is logged in (UC-ACC-02) and has opened the course detail page (UC-CRS-02) |
| Trigger | The user selects **Enrol** or **Leave course** |

**Main flow — enrol**

1. The user selects Enrol on the course detail page.
2. The system checks the authority `enrolment:self` and that the user is not an Administrator.
3. The system checks that the course exists and is Published (BR-CRS-01).
4. The system checks that the user is not a member of the course team.
5. The system checks that the user is not already enrolled.
6. The system creates the enrolment with status Active; no lesson has progress yet.
7. The system returns **201** and the page shows **Start learning**.

**Main flow — leave**

1. The learner selects Leave course and confirms.
2. The system marks the enrolment as Dropped and keeps the lesson progress (OQ-05).
3. The system returns **204**; the course disappears from My Courses.

**Alternate and exception flows**

Enrol:

- 2a. The user is an Administrator: **403** `ENROLMENT_FORBIDDEN`. The user lacks `enrolment:self`: **403** `ACCESS_DENIED`.
- 3a. The course does not exist: **404** `COURSE_NOT_FOUND`.
- 3b. The course is Draft or Hidden: **409** `COURSE_NOT_PUBLISHED`.
- 4a. The user is in the course team: **409** `COURSE_TEAM_CANNOT_ENROL`.
- 5a. The user is already enrolled (Active or Completed): **409** `ALREADY_ENROLLED`.
- 5b. The user had left the course: the same enrolment becomes Active again with its progress (it becomes Completed at once if every current lesson is already completed); the enrolment date is reset; **200**.
- 5c. Two enrol requests arrive at the same time: one succeeds, the other receives **409** `ALREADY_ENROLLED`.
- 5d. The course is in a PRIVATE category (first enrolment or enrolling again after leaving): **409** `COURSE_NOT_OPEN_FOR_ENROLMENT`.

Leave:

- 2a. The user is not enrolled, or already left: **404** `ENROLMENT_NOT_FOUND`.
- 2b. The course is completed: **409** `ENROLMENT_COMPLETED`.
- 2c. Leaving does not check the course status: it works for a Hidden or Draft course too.

**Postconditions**

- **Success (enrol):** the course is in My Courses and its lessons can be opened (UC-LRN-03).
- **Success (leave):** lessons can no longer be opened; the progress is kept for a later enrolment.
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef learner fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A0("Learner: open the course detail page"):::learner --> D0{" "}
    D0 -- "[wants to enrol]" --> A1("Learner: select <b>Enrol</b>"):::learner
    D0 -- "[wants to leave]" --> L1("Learner: select <b>Leave course</b> and confirm"):::learner

    A1 --> A2("PWA: POST /courses/{courseId}/enrolment"):::pwa --> D1{" "}
    D1 -- "[user is an Administrator]" --> X1("Server: answer 403 ENROLMENT_FORBIDDEN"):::server --> E1(("●")):::final
    D1 -- "[otherwise]" --> D2{" "}
    D2 -- "[course does not exist]" --> X2("Server: answer 404 COURSE_NOT_FOUND"):::server --> E2(("●")):::final
    D2 -- "[course exists]" --> D3{" "}
    D3 -- "[Draft or Hidden]" --> X3("Server: answer 409 COURSE_NOT_PUBLISHED"):::server --> E3(("●")):::final
    D3 -- "[Published]" --> D4{" "}
    D4 -- "[user is in the course team]" --> X4("Server: answer 409 COURSE_TEAM_CANNOT_ENROL"):::server --> E4(("●")):::final
    D4 -- "[otherwise]" --> D5{" "}
    D5 -- "[Active or Completed enrolment]" --> X5("Server: answer 409 ALREADY_ENROLLED"):::server --> E5(("●")):::final
    D5 -- "[not enrolled, category is PRIVATE]" --> X6("Server: answer 409 COURSE_NOT_OPEN_FOR_ENROLMENT"):::server --> E6(("●")):::final
    D5 -- "[Dropped enrolment]" --> B1("Server: set it Active again (lesson progress kept, OQ-05) and answer 200"):::server --> M1{" "}
    D5 -- "[no enrolment]" --> B2("Server: create an Active enrolment and answer 201"):::server --> M1
    M1 --> A9("PWA: show <b>Start learning</b> and add the course to My Courses"):::pwa --> E9(("●")):::final

    L1 --> L2("PWA: DELETE /courses/{courseId}/enrolment"):::pwa --> G1{" "}
    G1 -- "[not enrolled]" --> Y1("Server: answer 404 ENROLMENT_NOT_FOUND"):::server --> F1(("●")):::final
    G1 -- "[enrolment is Completed]" --> Y2("Server: answer 409 ENROLMENT_COMPLETED"):::server --> F2(("●")):::final
    G1 -- "[enrolment is Active]" --> C1("Server: mark the enrolment Dropped (lesson progress kept, OQ-05) and answer 204"):::server
    C1 --> L9("PWA: remove the course from My Courses"):::pwa --> F9(("●")):::final
    F9 ~~~ N["For every 4xx answer the PWA shows the error message."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor L as Learner
    participant P as PWA
    participant C as EnrolmentController
    participant S as EnrolmentService
    participant CM as Course module
    participant DB as PostgreSQL
    alt Enrol
        L->>P: select Enrol
        P->>C: POST /api/v1/learning/courses<br/>/{courseId}/enrolment
        C->>S: enrol(userId, isAdmin, courseId)
        break user is an Administrator
            S-->>C: error ENROLMENT_FORBIDDEN
            C-->>P: 403 ENROLMENT_FORBIDDEN
        end
        S->>CM: lockForEnrolment(courseId), findCourse(courseId)
        CM-->>S: course or empty
        break course does not exist
            S-->>C: error COURSE_NOT_FOUND
            C-->>P: 404 COURSE_NOT_FOUND
        end
        break course is Draft or Hidden
            S-->>C: error COURSE_NOT_PUBLISHED
            C-->>P: 409 COURSE_NOT_PUBLISHED
        end
        S->>CM: isCourseTeamMember(courseId, userId)
        CM-->>S: true or false
        break user is in the course team
            S-->>C: error COURSE_TEAM_CANNOT_ENROL
            C-->>P: 409 COURSE_TEAM_CANNOT_ENROL
        end
        S->>DB: SELECT enrolment of (user, course)
        DB-->>S: enrolment or none
        break Active or Completed enrolment exists
            S-->>C: error ALREADY_ENROLLED
            C-->>P: 409 ALREADY_ENROLLED
        end
        break category of the course is PRIVATE
            S-->>C: error COURSE_NOT_OPEN_FOR_ENROLMENT
            C-->>P: 409 COURSE_NOT_OPEN_FOR_ENROLMENT
        end
        S->>CM: findOrderedLessons(courseId)
        CM-->>S: current lessons (for the progress in the answer)
        alt Dropped enrolment exists
            S->>DB: UPDATE enrolment SET status = ACTIVE
            DB-->>S: updated (lesson progress was kept)
            S->>S: publish Enrolled
            S-->>C: enrolment, enrolled again
            C-->>P: 200 enrolment
        else no enrolment
            S->>DB: INSERT enrolment (status ACTIVE)
            DB-->>S: inserted
            Note over S,DB: UNIQUE (user_id, course_id): a parallel second request fails, 409 ALREADY_ENROLLED
            S->>S: publish Enrolled
            S-->>C: new enrolment
            C-->>P: 201 enrolment
        end
        P-->>L: show Start learning
    else Leave course
        L->>P: select Leave course and confirm
        P->>C: DELETE /api/v1/learning/courses<br/>/{courseId}/enrolment
        C->>S: leave(userId, courseId)
        S->>DB: SELECT enrolment of (user, course)
        DB-->>S: enrolment or none
        break no enrolment, or enrolment is Dropped
            S-->>C: error ENROLMENT_NOT_FOUND
            C-->>P: 404 ENROLMENT_NOT_FOUND
        end
        break enrolment is Completed
            S-->>C: error ENROLMENT_COMPLETED
            C-->>P: 409 ENROLMENT_COMPLETED
        end
        S->>DB: UPDATE enrolment SET status = DROPPED
        DB-->>S: updated (lesson_progress rows are kept, OQ-05)
        S->>S: publish LeftCourse
        S-->>C: done
        C-->>P: 204 No Content
        P-->>L: remove the course from My Courses
    end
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
2. The system returns the user's Active enrolments (the default status), the most recently studied first (last access, or the enrolment date if never studied), 20 per page (at most 50), whatever the publication state of the course.
3. Each card shows the course title, image, owner, progress percentage, last lesson studied and **Continue**.
4. The user may switch to the **Completed** tab; the system returns the Completed enrolments.
5. The user selects Continue, which starts UC-LRN-04 (resume).

**Alternate and exception flows**

- 2a. The user has no course in the tab: an empty state links to the catalogue (UC-CRS-01).
- 2b. The status filter is not Active or Completed (`DROPPED` is refused too), or `page`/`size` is not a number: **400** `VALIDATION_ERROR`.
- 2d. The title, image or owner name of a course cannot be read from the Course module: those fields are empty in the card.
- 2c. The device is offline: the PWA shows the list it saved last time (offline mode `read`).

**Postconditions**

- **Success:** the list is shown; nothing is changed.
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef learner fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A1("Learner: open My Courses<br/>(tab In progress)"):::learner --> M0{" "}
    M0 --> D1{" "}
    D1 -- "[device online]" --> A2("PWA: GET /my-courses?status=ACTIVE or COMPLETED"):::pwa --> D2{" "}
    D2 -- "[status valid]" --> B1("Server: read the user's enrolments with that status, most recently studied first, 20 per page, and calculate each progress"):::server
    B1 --> B2("Server: answer 200 with the course cards"):::server --> A3("PWA: save the list for offline use"):::pwa --> M1{" "}
    D1 -- "[device offline]" --> A4("PWA: read the list saved last time"):::pwa --> M1
    M1 --> D3{" "}
    D3 -- "[at least one course]" --> A5("PWA: show the cards with progress, last lesson and Continue"):::pwa --> D4{" "}
    D4 -- "[Learner selects Continue]" --> A6("Learner: resume the course (UC-LRN-04)"):::learner --> E1(("●")):::final
    D4 -- "[Learner switches tab]" --> M0
    D4 -- "[Learner leaves the page]" --> E2(("●")):::final
    D3 -- "[no course]" --> A7("PWA: show an empty state with a link to the catalogue"):::pwa --> E3(("●")):::final
    D2 -- "[status is not ACTIVE or COMPLETED]" --> X1("Server: answer 400 VALIDATION_ERROR"):::server --> E4(("●")):::final
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor L as Learner
    participant P as PWA
    participant C as EnrolmentController
    participant S as EnrolmentService
    participant CM as Course module
    participant DB as PostgreSQL
    L->>P: open My Courses (tab In progress)
    alt device online
        P->>C: GET /api/v1/learning/my-courses<br/>?status=ACTIVE&page=0&size=20
        break status is not ACTIVE or COMPLETED
            C-->>P: 400 VALIDATION_ERROR
        end
        C->>S: myCourses(userId, ACTIVE, page)
        S->>DB: SELECT enrolments of the user with that status, most recently studied first, 20 per page
        DB-->>S: page of enrolments
        S->>CM: findCourses(courseIds), findLessons(lastLessonIds)
        CM-->>S: titles, images, owners, last lesson titles
        loop for each course on the page
            S->>CM: findOrderedLessons(courseId)
            CM-->>S: current lessons
            S->>DB: SELECT completed lesson_progress of the enrolment
            DB-->>S: completed lessons
            S->>S: progress = ⌊100 × completed current lessons / current lessons⌋
        end
        S-->>C: page of course cards
        C-->>P: 200 page of course cards
        P->>P: save the list for offline use
    else device offline
        P->>P: read the list saved last time
    end
    P-->>L: show the cards, or an empty state with a link to the catalogue
```

---

## UC-LRN-03: Study a lesson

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
2. The system returns the outline: chapters and lessons in the instructor's order, each with its state (Completed, In progress, Not started) and the course progress.
3. The learner selects a lesson.
4. The system checks that the enrolment grants access, that the course is Published and that the lesson belongs to the course (and is not locked), and returns its saved position, the previous and next lessons and the lesson material (`contentUrl` and `content`, read from the Course module only after those checks pass). Opening a lesson writes nothing.
5. The PWA shows the material (video, document, slides or text) at the saved position.
6. The learner uses Previous / Next to move through the course in order.

**Alternate and exception flows**

- 2a. The user is not enrolled or has left the course: **403** `NOT_ENROLLED` (FR-LRN-11). The user is enrolled but the STUDENT role no longer holds `learning:study`: **403** `STUDY_FORBIDDEN`.
- 2b. The outline of an enrolled learner whose course is Hidden or Draft is still returned; if every lesson is completed but the enrolment is still Active, the outline request marks it Completed (and publishes `CourseCompleted`).
- 4a. The lesson is not in this course (for example it was removed): **404** `LESSON_NOT_FOUND`.
- 4b. Only when lesson locking is switched on (OQ-02): an earlier lesson is not completed: **403** `LESSON_LOCKED` with `nextRequiredLessonId`; the PWA opens that lesson instead.
- 4c. The course is not Published (hidden by its owner or an Administrator, or Draft): **403** `COURSE_NOT_AVAILABLE`; the outline is still available.
- 5a. The device is offline and the lesson was downloaded: UC-OFF-03 shows it from the device.

**Postconditions**

- **Success:** the lesson is shown; nothing is stored by opening it — the player then saves the position (UC-LRN-04).
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef learner fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A1("Learner: open the course player"):::learner --> A2("PWA: GET /courses/{courseId}/outline"):::pwa --> D1{" "}
    D1 -- "[enrolled: Active or Completed]" --> B1("Server: answer 200 with chapters, lessons with their state and the course progress (served in any course status)"):::server
    B1 --> A3("PWA: show the outline"):::pwa --> M0{" "}
    M0 --> A4("Learner: select a lesson, or Previous / Next"):::learner --> D2{" "}
    D2 -- "[device online]" --> M1{" "} --> A5("PWA: GET /courses/{courseId}/lessons/{lessonId}"):::pwa --> D3{" "}
    D3 -- "[otherwise]" --> B2("Server: answer 200 with the saved position, the previous and next lessons and the material"):::server
    B2 --> A6("PWA: show the material and seek to the saved position"):::pwa --> M2{" "}
    D3 -- "[course not Published]" --> X4("Server: answer 403 COURSE_NOT_AVAILABLE"):::server --> E4(("●")):::final
    D2 -- "[device offline and lesson downloaded]" --> A7("PWA: show the lesson from the device (UC-OFF-03)"):::pwa --> M2
    M2 --> A8("Learner: study the lesson; the player saves the position (UC-LRN-04)"):::learner --> D4{" "}
    D4 -- "[another lesson]" --> M0
    D4 -- "[leaves the player]" --> E9(("●")):::final
    D3 -- "[lesson not in the course]" --> X2("Server: answer 404 LESSON_NOT_FOUND"):::server --> A9("PWA: refresh the outline"):::pwa --> M0
    D3 -- "[locking on and an earlier lesson not completed]" --> X3("Server: answer 403 LESSON_LOCKED with nextRequiredLessonId"):::server --> A10("PWA: open the required lesson instead"):::pwa --> M1
    D1 -- "[not enrolled or left]" --> X1("Server: answer 403 NOT_ENROLLED"):::server
    D3 -- "[not enrolled or left]" --> X1
    X1 --> A11("PWA: show the Enrol button"):::pwa --> E1(("●")):::final
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor L as Learner
    participant P as PWA
    participant C as StudyController
    participant S as StudyService
    participant CM as Course module
    participant DB as PostgreSQL
    L->>P: open the course player
    P->>C: GET /api/v1/learning/courses<br/>/{courseId}/outline
    C->>S: outline(userId, courseId)
    S->>DB: SELECT enrolment of (user, course)
    DB-->>S: enrolment or none
    break not enrolled, or enrolment is Dropped
        S-->>C: error NOT_ENROLLED
        C-->>P: 403 NOT_ENROLLED
    end
    S->>CM: findOrderedLessons(courseId)
    CM-->>S: chapters and lessons in order
    S->>DB: SELECT lesson_progress of the enrolment
    DB-->>S: progress rows
    S->>S: state of each lesson and course progress
    S-->>C: outline
    C-->>P: 200 chapters, lessons with state, progress
    P-->>L: show the outline
    L->>P: select a lesson
    P->>C: GET /api/v1/learning/courses<br/>/{courseId}/lessons/{lessonId}
    C->>S: openLesson(userId, courseId, lessonId)
    S->>DB: SELECT enrolment of (user, course)
    DB-->>S: enrolment or none
    break not enrolled, or enrolment is Dropped
        S-->>C: error NOT_ENROLLED
        C-->>P: 403 NOT_ENROLLED
    end
    S->>CM: findCourse(courseId)
    CM-->>S: course
    break course is missing or not Published
        S-->>C: error COURSE_NOT_AVAILABLE
        C-->>P: 403 COURSE_NOT_AVAILABLE
    end
    S->>CM: findOrderedLessons(courseId)
    CM-->>S: lessons in order
    break lesson is not in the course
        S-->>C: error LESSON_NOT_FOUND
        C-->>P: 404 LESSON_NOT_FOUND
    end
    break locking is on and an earlier lesson is not completed
        S-->>C: error LESSON_LOCKED (nextRequiredLessonId)
        C-->>P: 403 LESSON_LOCKED
    end
    S->>DB: SELECT lesson_progress of the lesson
    DB-->>S: saved position or none
    S->>CM: findLessonMaterial(courseId, lessonId)
    CM-->>S: contentUrl, content
    S-->>C: lesson view with the material
    C-->>P: 200 saved position, previous and next lesson, material
    P-->>L: show the lesson at the saved position
```

---

## UC-LRN-04: Save and resume position

| Field | Value |
|---|---|
| ID | UC-LRN-04 |
| Name | Save and Resume Position |
| Primary actor | Learner (the player saves on the learner's behalf) |
| Goal | Continue a lesson and a course exactly where the learner stopped |
| Related FR | FR-LRN-06, FR-LRN-07 |
| Related US | US-09 |
| Preconditions | The learner is enrolled and has a lesson open (UC-LRN-03) |
| Trigger | The lesson opens (the player re-sends the saved position, or 0 if the lesson was never studied), 15 seconds pass while studying, the learner pauses or leaves the lesson; or the learner selects **Continue** |

**Main flow — save**

1. The player sends the position: seconds for a video, a percentage (0–100) for a document, slides or text, and the time the learner was there.
2. The system checks the enrolment (and `learning:study`), that the course is Published, and the lesson.
3. The system keeps the newest position by time and the furthest point ever reached.
4. The system records the lesson as the last lesson studied.
5. If the furthest point reached of a video, a document or slides reaches the threshold (90 % by default; a video of unknown duration counts as reached), the system completes the lesson (UC-LRN-05). A text lesson is never completed by a position. This check runs after every save, also in case 3a.
6. The system returns the stored position and the course progress.

**Main flow — resume**

1. The learner selects Continue on a My Courses card.
2. The system returns the last lesson studied and its saved position.
3. The PWA opens that lesson and seeks to the position.

**Alternate and exception flows**

Save:

- 1a. Neither seconds nor percentage is sent (`errors.position`), or a value is out of range (negative seconds, percentage outside 0 to 100): **400** `VALIDATION_ERROR`.
- 2a. The enrolment is missing or dropped: **403** `NOT_ENROLLED`; `learning:study` lost: **403** `STUDY_FORBIDDEN`; the course is not Published: **403** `COURSE_NOT_AVAILABLE`; the lesson is locked (locking on): **403** `LESSON_LOCKED`; the lesson is not in the course: **404** `LESSON_NOT_FOUND`.
- 1b. The device is offline: the position is queued instead (UC-OFF-04).
- 3a. The update is older than the stored one (for example a delayed request): the stored position is kept, the furthest point still grows (step 5 still applies), and the response says `applied: false`.
- 3b. The device clock is ahead of the server: the server time is used (BR-OFF-04).
- 3c. A video position beyond the video length is cut to the length.

Resume:

- 2a. The learner never opened a lesson: the first lesson not completed, reason `NOT_STARTED`.
- 2b. The last lesson was removed from the course: the first lesson not completed, reason `LAST_LESSON_REMOVED`.
- 2c. The course is completed: the first lesson, for review, reason `COURSE_COMPLETED`.
- 2d. The course is not Published: resume still answers (it has no publication check); opening the lesson then fails with `COURSE_NOT_AVAILABLE`.
- 2e. The enrolment is missing or dropped: **403** `NOT_ENROLLED`.

**Postconditions**

- **Success:** the position and the last lesson studied are stored; reopening the lesson starts there (AT-02).
- **Failure:** nothing is changed; the stored position stays as it was.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef learner fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> D0{" "}
    D0 -- "[save the position]" --> A1("Learner: open, play, pause<br/>or leave a lesson"):::learner
    D0 -- "[resume a course]" --> R1("Learner: select <b>Continue</b><br/>on a My Courses card"):::learner

    A1 --> A2("PWA: take the position and<br/>the time it was recorded"):::pwa --> D1{" "}
    D1 -- "[device offline]" --> X1("PWA: queue SAVE_POSITION<br/>(UC-OFF-04)"):::pwa --> E1(("●")):::final
    D1 -- "[device online]" --> A3("PWA: PUT .../lessons/{lessonId}/position"):::pwa --> D2{" "}
    D2 -- "[request invalid]" --> X2("Server: answer 400, 403 (including COURSE_NOT_AVAILABLE) or 404"):::server --> E2(("●")):::final
    D2 -- "[valid]" --> B1("Server: use the server time if recordedAt<br/>is in the future, and cut a video<br/>position to the video length"):::server --> D3{" "}
    D3 -- "[newer than stored]" --> B2("Server: store the position<br/>and the last lesson studied"):::server --> M1{" "}
    D3 -- "[older]" --> B3("Server: keep the stored position<br/>(applied: false)"):::server --> M1
    M1 --> B4("Server: raise the furthest point<br/>if the new position is further"):::server --> D4{" "}
    D4 -- "[video, document or slides<br/>and furthest point reaches the threshold (90 %)]" --> B5("Server: complete the lesson<br/>(UC-LRN-05)"):::server --> M2{" "}
    D4 -- "[otherwise]" --> M2
    M2 --> B6("Server: answer 200 with the position<br/>and the course progress"):::server
    B6 --> A9("PWA: show the lesson state<br/>and the course progress"):::pwa --> E9(("●")):::final

    R1 --> R2("PWA: GET /courses/{courseId}/resume"):::pwa --> G1{" "}
    G1 -- "[not enrolled]" --> Y1("Server: answer 403<br/>NOT_ENROLLED"):::server --> F1(("●")):::final
    G1 -- "[enrolled]" --> G2{" "}
    G2 -- "[course is Completed]" --> C1("Server: choose the first lesson<br/>(COURSE_COMPLETED)"):::server --> M3{" "}
    G2 -- "[nothing studied or<br/>last lesson removed]" --> C2("Server: choose the first lesson<br/>not completed (NOT_STARTED<br/>or LAST_LESSON_REMOVED)"):::server --> M3
    G2 -- "[otherwise]" --> C3("Server: choose the last<br/>lesson studied (LAST_LESSON)"):::server --> M3
    M3 --> C4("Server: answer 200 with the lesson<br/>and its saved position"):::server
    C4 --> R9("PWA: open the lesson and<br/>seek to the position"):::pwa --> F9(("●")):::final

    E9 ~~~ N1["Save: seconds for a video; percent for a document, slides or text. On opening: the saved position from endpoint 6, or 0 if the lesson was never studied."]:::note
    N1 ~~~ N2["Request invalid: 400 VALIDATION_ERROR, 403 NOT_ENROLLED, 403 LESSON_LOCKED (locking on) or 404 LESSON_NOT_FOUND. For every 4xx answer the PWA shows the error message."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor L as Learner
    participant P as PWA player
    participant C as StudyController
    participant S as StudyService
    participant CM as Course module
    participant DB as PostgreSQL
    alt Save the position
        L->>P: open, play, pause or leave a lesson
        Note over P: on opening: the saved position from endpoint 6 (0 only if never studied), then every 15 s, on pause and before leaving
        P->>C: PUT /api/v1/learning/courses<br/>/{courseId}/lessons/{lessonId}<br/>/position
        break neither positionSeconds nor positionPercent
            C-->>P: 400 VALIDATION_ERROR
        end
        C->>S: savePosition(userId, courseId, lessonId, position, recordedAt, mode = LATEST)
        Note right of S: LATEST: the newest recordedAt wins (online save). FURTHEST: the furthest position wins (offline sync, BR-OFF-02)
        S->>DB: SELECT enrolment of (user, course)
        DB-->>S: enrolment or none
        break not enrolled, or enrolment is Dropped
            S-->>C: error NOT_ENROLLED
            C-->>P: 403 NOT_ENROLLED
        end
        S->>CM: findCourse(courseId), findOrderedLessons(courseId)
        CM-->>S: course status, lessons in order
        break course is not Published
            S-->>C: error COURSE_NOT_AVAILABLE
            C-->>P: 403 COURSE_NOT_AVAILABLE
        end
        break lesson is not in the course
            S-->>C: error LESSON_NOT_FOUND
            C-->>P: 404 LESSON_NOT_FOUND
        end
        break locking is on and an earlier lesson is not completed
            S-->>C: error LESSON_LOCKED
            C-->>P: 403 LESSON_LOCKED
        end
        S->>S: recordedAt in the future becomes the server time, a video position is cut to the video length
        S->>DB: SELECT lesson_progress of (enrolment, lesson)
        DB-->>S: stored position or none
        alt newer than the stored position
            S->>DB: UPSERT lesson_progress position, UPDATE enrolment last lesson studied
        else older than the stored position
            S->>S: keep the stored position (applied = false)
        end
        S->>DB: UPDATE the furthest point if the new position is further
        opt video, document or slides and furthest point reaches the threshold and not completed yet
            S->>S: complete the lesson (UC-LRN-05)
        end
        S-->>C: stored position, applied, course progress
        C-->>P: 200 position, applied, course progress
        P-->>L: show the state and the progress
    else Resume (Continue)
        L->>P: select Continue on a My Courses card
        P->>C: GET /api/v1/learning/courses<br/>/{courseId}/resume
        C->>S: resume(userId, courseId)
        S->>DB: SELECT enrolment of (user, course)
        DB-->>S: enrolment with the last lesson studied, or none
        break not enrolled, or enrolment is Dropped
            S-->>C: error NOT_ENROLLED
            C-->>P: 403 NOT_ENROLLED
        end
        S->>CM: findOrderedLessons(courseId)
        CM-->>S: current lessons in order
        S->>DB: SELECT lesson_progress of the enrolment
        DB-->>S: positions and completions
        alt course is Completed
            S->>S: first lesson, reason COURSE_COMPLETED
        else no lesson studied yet
            S->>S: first lesson not completed, reason NOT_STARTED
        else last lesson was removed from the course
            S->>S: first lesson not completed, reason LAST_LESSON_REMOVED
        else otherwise
            S->>S: last lesson studied and its position, reason LAST_LESSON
        end
        S-->>C: lessonId, position, reason
        C-->>P: 200 lessonId, position, reason
        P->>P: open the lesson (UC-LRN-03) and seek to the position
        P-->>L: the lesson at the saved position
    end
```

---

## UC-LRN-05: Complete lessons and track progress

| Field | Value |
|---|---|
| ID | UC-LRN-05 |
| Name | Complete Lessons and Track Progress |
| Primary actor | Learner |
| Goal | Mark lessons as completed and see the course progress and completion |
| Related FR | FR-LRN-08, FR-LRN-09, FR-LRN-10 (Could), FR-LRN-13 (Could) |
| Related US | US-09 |
| Preconditions | The learner is enrolled and has the lesson open |
| Trigger | The learner selects **Mark as completed**, or a video / document / slides reach 90 % (BR-LRN-02) |

**Main flow**

1. The learner selects Mark as completed (text, document or slides), or the player reports 90 % (video, document or slides).
2. The system marks the lesson as Completed with the time.
3. The system recalculates the progress: completed lessons divided by the lessons of the course, rounded down (BR-LRN-01).
4. When every lesson is completed, the system marks the enrolment as Completed (FR-LRN-10).
5. The system returns the progress and the next lesson; the outline shows a check mark.

**Alternate and exception flows**

- 1a. A video watched less than the threshold (90 % by default) and not completed yet is marked manually (for a lesson already completed see 2a): **422** `COMPLETION_THRESHOLD_NOT_MET` (with `thresholdPercent`). A video of unknown duration passes. A text, document or slides lesson can always be marked manually.
- 1c. The enrolment is missing or dropped: **403** `NOT_ENROLLED`; `learning:study` lost: **403** `STUDY_FORBIDDEN`; the course is not Published: **403** `COURSE_NOT_AVAILABLE`; the lesson is locked: **403** `LESSON_LOCKED`; the lesson is not in the course: **404** `LESSON_NOT_FOUND`.
- 1d. `recordedAt` is optional and a future value becomes the server time; two simultaneous writes that collide: **409** `CONCURRENT_UPDATE`.
- 1b. The device is offline: the completion is queued (UC-OFF-04).
- 2a. The lesson is already completed: nothing changes, no second event is published and the same answer is returned (safe to repeat, NFR-REL-05); the check "every lesson completed" is run again, which repairs a course left Active by concurrent completions.
- 3a. The instructor added or removed lessons (FR-LRN-13): progress is calculated from the lessons the course has now; completions of removed lessons are ignored; a completed course stays completed.

**Postconditions**

- **Success:** the lesson is Completed and the progress percentage is up to date (AT-03). Events `LessonCompleted` and, at the end, `CourseCompleted` are published for other modules.
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef learner fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> D0{" "}
    D0 -- "[Learner selects Mark as completed]" --> D1{" "}
    D1 -- "[device online]" --> A2("PWA: POST /courses/{courseId}/lessons/{lessonId}/complete"):::pwa --> D2{" "}
    D2 -- "[request invalid]" --> X1("Server: answer 403 (including COURSE_NOT_AVAILABLE) or 404"):::server --> E2(("●")):::final
    D2 -- "[not completed, video and furthest point below 90 %]" --> X2("Server: answer 422 COMPLETION_THRESHOLD_NOT_MET"):::server --> E3(("●")):::final
    D2 -- "[else]" --> M1{" "}
    D2 -- "[already completed]" --> M2{" "}
    D0 -- "[furthest point of a video, document or slides reaches 90 % (UC-LRN-04)]" --> M1
    M1 --> B1("Server: mark the lesson Completed with the time and publish LessonCompleted"):::server
    B1 --> B2("Server: progress = ⌊100 × completed current lessons / current lessons⌋"):::server --> D4{" "}
    D4 -- "[every current lesson completed]" --> B3("Server: mark the enrolment Completed and publish CourseCompleted"):::server --> M2
    D4 -- "[otherwise]" --> M2
    M2 --> B4("Server: answer 200 with the progress and the next lesson"):::server
    B4 --> A3("PWA: show the check mark and the new percentage"):::pwa --> E9(("●")):::final
    D1 -- "[device offline]" --> A1("PWA: queue COMPLETE_LESSON (UC-OFF-04)"):::pwa --> E1(("●")):::final
    E9 ~~~ N["Request invalid: 403 NOT_ENROLLED, 403 STUDY_FORBIDDEN, 403 COURSE_NOT_AVAILABLE, 403 LESSON_LOCKED (locking on) or 404 LESSON_NOT_FOUND.<br/>For every 4xx answer the PWA shows the error message."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor L as Learner
    participant P as PWA
    participant C as StudyController
    participant S as StudyService
    participant CM as Course module
    participant DB as PostgreSQL
    L->>P: select Mark as completed
    P->>C: POST /api/v1/learning/courses<br/>/{courseId}/lessons/{lessonId}<br/>/complete
    C->>S: complete(userId, courseId, lessonId, recordedAt)
    S->>DB: SELECT enrolment of (user, course)
    DB-->>S: enrolment or none
    break not enrolled, or enrolment is Dropped
        S-->>C: error NOT_ENROLLED
        C-->>P: 403 NOT_ENROLLED
    end
    S->>CM: findCourse(courseId), findOrderedLessons(courseId)
    CM-->>S: course status, current lessons in order
    break course is not Published
        S-->>C: error COURSE_NOT_AVAILABLE
        C-->>P: 403 COURSE_NOT_AVAILABLE
    end
    break lesson is not in the course
        S-->>C: error LESSON_NOT_FOUND
        C-->>P: 404 LESSON_NOT_FOUND
    end
    break locking is on and an earlier lesson is not completed
        S-->>C: error LESSON_LOCKED
        C-->>P: 403 LESSON_LOCKED
    end
    S->>DB: SELECT lesson_progress of (enrolment, lesson)
    DB-->>S: furthest point and completed_at
    alt already completed
        S-->>C: same progress and next lesson (nothing changed)
        C-->>P: 200 progress, next lesson
    else video and furthest point below the threshold
        S-->>C: error COMPLETION_THRESHOLD_NOT_MET
        C-->>P: 422 COMPLETION_THRESHOLD_NOT_MET
    else otherwise
        S->>DB: UPSERT lesson_progress SET completed_at
        S->>S: publish LessonCompleted
        S->>S: progress = ⌊100 × completed current lessons / current lessons⌋
        opt every current lesson is completed
            S->>DB: UPDATE enrolment SET status = COMPLETED, completed_at
            S->>S: publish CourseCompleted
        end
        S-->>C: progress and next lesson
        C-->>P: 200 progress, next lesson
    end
    P-->>L: check mark and the new percentage
    Note over S,DB: completion at the threshold (UC-LRN-04) runs the same steps from UPSERT
```

---

## UC-LRN-06: View learners' progress

| Field | Value |
|---|---|
| ID | UC-LRN-06 |
| Name | View Learners' Progress |
| Primary actor | Instructor (course owner or teaching assistant: a user holding `course:learners:read` in the course) |
| Goal | See who studies the course and how far each learner is |
| Related FR | FR-LRN-12 (Could) |
| Related US | – |
| Preconditions | The user is the owner or a teaching assistant of the course (BR-CRS-03). A platform Administrator outside the team has no access. |
| Trigger | The instructor opens the Learners tab of the course |

**Main flow**

1. The instructor opens the Learners tab.
2. The system checks that the course exists, then that the caller's course roles hold `course:learners:read` (owner `COURSE_ADMIN` and teaching assistant `INSTRUCTOR`). The course status is not checked.
3. The system returns the learners, the most recently active first, 20 per page, with name, status, progress and dates.
4. The instructor may filter by status (Active, Completed, Dropped).

**Alternate and exception flows**

- 2a. The course does not exist: **404** `COURSE_NOT_FOUND`.
- 2b. The user is not in the course team (a platform Administrator who is not on the team included): **403** `NOT_COURSE_TEAM`.
- 4a. The status filter is not `ACTIVE`, `COMPLETED` or `DROPPED`: **400** `VALIDATION_ERROR`. Without a filter every status is listed, dropped learners included.

**Postconditions**

- **Success:** the list is shown; nothing is changed.
- **Failure:** nothing is changed; the page shows the error.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef learner fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A1("Instructor: open the Learners tab of the course"):::learner --> M0{" "}
    M0 --> A2("PWA: GET /courses/{courseId}/learners?status=&page="):::pwa --> D1{" "}
    D1 -- "[course exists]" --> D2{" "}
    D2 -- "[user holds course:learners:read]" --> B1("Server: read the learners of the course, most recently active first, 20 per page, with status, progress, dates and names"):::server
    B1 --> B2("Server: answer 200 with the page of learners"):::server --> A3("PWA: show the table of learners"):::pwa --> D3{" "}
    D3 -- "[filter by status or change page]" --> M0
    D3 -- "[done]" --> E9(("●")):::final
    D1 -- "[course does not exist]" --> X1("Server: answer 404 COURSE_NOT_FOUND"):::server --> E1(("●")):::final
    D2 -- "[user lacks course:learners:read]" --> X2("Server: answer 403 NOT_COURSE_TEAM"):::server --> E2(("●")):::final
    E9 ~~~ N["For every 4xx answer the PWA shows the error message."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor I as Instructor
    participant P as PWA
    participant C as CourseLearnersController
    participant S as CourseLearnersService
    participant CM as Course module
    participant AM as Account module
    participant DB as PostgreSQL
    I->>P: open the Learners tab
    P->>C: GET /api/v1/learning/courses<br/>/{courseId}/learners?status=&page=
    C->>S: learners(userId, courseId, status, page)
    S->>CM: findCourse(courseId)
    CM-->>S: course or empty
    break course does not exist
        S-->>C: error COURSE_NOT_FOUND
        C-->>P: 404 COURSE_NOT_FOUND
    end
    S->>CM: courseRolesOf(courseId, userId)
    CM-->>S: roles; permission course:learners:read checked
    break user lacks course:learners:read
        S-->>C: error NOT_COURSE_TEAM
        C-->>P: 403 NOT_COURSE_TEAM
    end
    S->>DB: SELECT enrolments of the course (status filter), most recently active first, 20 per page
    DB-->>S: page of enrolments
    S->>CM: findOrderedLessons(courseId)
    CM-->>S: current lessons
    S->>DB: SELECT completed lesson_progress of these enrolments
    DB-->>S: completed lessons
    S->>AM: names of these users
    AM-->>S: learner names
    S->>S: progress of each learner
    S-->>C: page of learners
    C-->>P: 200 page of learners
    P-->>I: table of learners
```

---

## UC-OFF-04: Record progress offline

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
3. For each position or completion, the PWA creates an operation: a new `operationId` (UUID), the type (`SAVE_POSITION` or `COMPLETE_LESSON`), the course and lesson ids, the position, the time it happened and the user id.
4. The PWA stores the operation in the IndexedDB queue with state **Pending** (SRS 9.5).
5. The PWA updates the screen at once: the position, the check mark and the progress shown are calculated on the device.
6. When the connection returns, UC-OFF-06 starts.

**Alternate and exception flows**

- 3a. Several positions for the same lesson: the PWA may keep only the furthest one before sending (BR-OFF-02).
- 3b. A video below 90 % cannot be marked as completed offline either; the button stays disabled.
- 4a. The device is restarted: the queue is in IndexedDB and survives (AT-08).
- 4b. Another user logs in on the device: the queue belongs to its user only (NFR-PWA-10, UC-OFF-07).

**Postconditions**

- **Success:** every offline action is stored once in the queue with a unique id, waiting for synchronisation.
- **Failure:** none on the server; nothing is sent until UC-OFF-06.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef learner fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> A1("PWA: detect that the device is offline and show the offline indicator"):::pwa --> M0{" "}
    M0 --> A2("Learner: study a downloaded lesson (UC-OFF-03)"):::learner --> D1{" "}
    D1 -- "[position changed]" --> A3("PWA: create a SAVE_POSITION operation"):::pwa --> M1{" "}
    D1 -- "[Learner selects Mark as completed]" --> A4("PWA: create a COMPLETE_LESSON operation"):::pwa --> M1
    M1 --> A5("PWA: give it a new operationId (UUID), the course and lesson ids, the time and the user id"):::pwa
    A5 --> A6("PWA: store it in the IndexedDB queue as Pending"):::pwa --> A7("PWA: update the position, check mark and progress on screen"):::pwa --> D2{" "}
    D2 -- "[still offline]" --> M0
    D2 -- "[connection returns]" --> A8("PWA: start the synchronisation (UC-OFF-06)"):::pwa --> E9(("●")):::final
    E9 ~~~ N["Mark as completed stays disabled for a video below 90 %.<br/>The queue belongs to the logged-in user and survives a restart (AT-08)."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    actor L as Learner
    participant P as PWA
    participant Q as IndexedDB queue
    L->>P: study a downloaded lesson while offline
    P->>P: show the offline indicator
    loop each new position or completion
        P->>P: create the operation (operationId = new UUID, type, courseId, lessonId, position, recordedAt, userId)
        P->>Q: put the operation, state Pending
        Q-->>P: stored
        P-->>L: update the position, check mark and progress on screen
    end
    Note over P: Mark as completed stays disabled for a video below 90 %
    Note over Q: the queue belongs to the logged-in user and survives closing the app and restarting the device
    P->>P: connection returns, start the synchronisation (UC-OFF-06)
```

---

## UC-OFF-06: Synchronise offline work

| Field | Value |
|---|---|
| ID | UC-OFF-06 |
| Name | Synchronise Offline Work |
| Primary actor | Learner |
| Goal | Apply the offline queue on the server exactly once and show the result |
| Related FR | FR-OFF-09, FR-OFF-10, FR-OFF-11 (Could), FR-OFF-12 |
| Related US | US-17 |
| Preconditions | The queue holds Pending or Failed operations (UC-OFF-04) |
| Trigger | The connection returns, the app starts with a non-empty queue, or the learner selects **Retry** |

**Main flow**

1. The PWA marks up to 100 queued operations as **Syncing**.
2. If the access token has expired, the PWA refreshes it first (`POST /api/v1/auth/refresh`, API_REFERENCE.md).
3. The PWA sends them in one request `POST /api/v1/learning/sync`.
4. The system orders the operations by the time they happened (BR-OFF-04), then by their position in the request.
5. For each operation, the system computes a digest of its content (type, course, lesson, time, position) and looks up the receipt of the pair (user, `operationId`) in `sync_operations`. If a receipt exists with the same digest (or an older receipt without a digest), it answers `DUPLICATE` with the stored result and code (FR-OFF-12). If the digest differs, it answers `REJECTED` with `OPERATION_ID_REUSED`. Otherwise it applies the operation, in its own transaction, and stores the receipt in that transaction: positions keep the furthest (BR-OFF-02), completions are never reverted. Receipts older than 90 days are deleted by a scheduled cleanup.
6. The system returns one result per operation, in the order sent, and the new progress of each course touched.
7. The PWA marks `APPLIED`, `DUPLICATE` and `IGNORED` as **Synced** and removes them from the queue, marks `REJECTED` (and a `DUPLICATE` whose `previousStatus` is `REJECTED`) as **Rejected** and tells the learner why, and refreshes the progress shown.
8. If operations remain, the PWA repeats from step 1.

**Alternate and exception flows**

- 3a. The network fails or the server answers 5xx: the operations become **Failed** and are retried after 1, 2, 4, … seconds, at most 60 (FR-OFF-10); the learner can also select Retry.
- 3b. **401**: the PWA refreshes the token once and retries; if the refresh fails, the queue is kept and the learner is asked to log in again.
- 3c. More than 100 operations: sent in several requests; one request with more than 100 gets **400** `SYNC_BATCH_TOO_LARGE`. (The offline practice endpoint `POST /api/v1/offline/sync` answers **400** `VALIDATION_ERROR` instead.)
- 5a. An operation has a missing or invalid field (`VALIDATION_ERROR`) or breaks a rule (for example the learner left the course: `NOT_ENROLLED`, or a video below 90 %: `COMPLETION_THRESHOLD_NOT_MET`): that operation is `REJECTED`, the others are still applied. A `REJECTED` for `VALIDATION_ERROR` is not stored in `sync_operations`; an `operationId` that is missing or not a UUID makes the whole request fail with **400** `VALIDATION_ERROR`. Other rejections such as `NOT_ENROLLED`, `STUDY_FORBIDDEN`, `LESSON_NOT_FOUND`, `LESSON_LOCKED` and `COMPLETION_THRESHOLD_NOT_MET` are stored, so a resend answers `DUPLICATE` with the same code.
- 5b. The same operation is sent twice (lost answer, two tabs): the second answers `DUPLICATE` with the result and code stored the first time, and changes nothing. If two requests carry the same `operationId` at the same moment, the loser re-reads the winner's receipt and answers `DUPLICATE` (same digest) or `REJECTED` `OPERATION_ID_REUSED` (different digest).
- 5d. The same `operationId` is reused for a different operation: `REJECTED` `OPERATION_ID_REUSED`; the receipt is never overwritten.
- 5e. The course is not Published (hidden, draft or missing): `REJECTED` `COURSE_NOT_AVAILABLE`, not stored, so the same operation is applied when it is sent again after the course is restored.
- 5f. An optimistic-lock failure, or a constraint failure with no receipt found: `REJECTED` `CONCURRENT_UPDATE`, not stored; the device may retry.
- 5g. Each response also carries `progress` for every course touched, and `previousStatus` (only for `DUPLICATE`).
- 5c. Another device stored a further position: the offline position is `IGNORED` (furthest wins).

**Postconditions**

- **Success:** each operation has taken effect at most once; the progress on the server matches the device (AT-08).
- **Failure:** the operations stay in the queue (Failed or Rejected) and nothing is applied twice.

**Activity diagram**

```mermaid
%%{init: {'flowchart': {'wrappingWidth': 320}}}%%
flowchart TD
    classDef initial fill:#000,stroke:#888
    classDef final fill:#fff,stroke:#000,stroke-width:2px,color:#000,font-size:20px
    classDef learner fill:#ffffff,stroke:#333,color:#1d2733
    classDef pwa fill:#e3ebf6,stroke:#333,color:#1d2733
    classDef server fill:#ececec,stroke:#333,color:#1d2733
    classDef note fill:#fffbe6,stroke:#999,stroke-dasharray:4 3,color:#333
    S((" ")):::initial --> M0{" "}
    M0 --> A1("PWA: take up to 100 Pending or Failed<br/>operations and mark them <b>Syncing</b>"):::pwa
    A1 --> A2("PWA: refresh the access token<br/>if it has expired"):::pwa
    A2 --> A3("PWA: POST /api/v1/learning/sync"):::pwa --> D2{" "}
    D2 -- "[request reaches the server]" --> B1("Server: receive the batch"):::server --> G0{" "}
    G0 -- "[token accepted]" --> G1{" "}
    G1 -- "[body readable, at most 100 operations,<br/>every operationId a UUID]" --> B2("Server: sort the operations<br/>by recordedAt"):::server --> L1{" "}
    L1 -- "[next operation]" --> G3{" "}
    G3 -- "[operationId already<br/>in sync_operations for this user]" --> B3("Server: result DUPLICATE with the<br/>stored previousStatus and code"):::server --> M4{" "}
    G3 -- "[new operationId,<br/>a field is invalid]" --> B9("Server: result REJECTED<br/>VALIDATION_ERROR (not stored)"):::server --> M4
    G3 -- "[otherwise]" --> B6("Server: in one transaction: apply it or not<br/>(APPLIED, IGNORED if a further position<br/>is stored, REJECTED with the code of a<br/>failed rule) and store the result<br/>in sync_operations"):::server --> M4
    M4 --> L1
    L1 -- "[no operation left]" --> B8("Server: answer 200 with one result per<br/>operation and the progress of each course touched"):::server --> L2{" "}
    L2 -- "[next result]" --> D3{" "}
    D3 -- "[REJECTED, or DUPLICATE with<br/>previousStatus REJECTED]" --> A4("PWA: mark <b>Rejected</b><br/>and show the reason"):::pwa --> M5{" "}
    D3 -- "[otherwise]" --> A5("PWA: mark <b>Synced</b> and<br/>remove it from the queue"):::pwa --> M5
    M5 --> L2
    L2 -- "[no result left]" --> A6("PWA: refresh the progress shown"):::pwa --> M2{" "}
    G1 -- "[otherwise]" --> X1("Server: answer 400"):::server --> A11("PWA: mark <b>Rejected</b><br/>and show the error"):::pwa --> M2
    G0 -- "[access token rejected]" --> X2("Server: answer 401"):::server --> A7("PWA: refresh the token once"):::pwa --> D4{" "}
    D4 -- "[refresh succeeded]" --> A9("PWA: mark the operations<br/>Pending again"):::pwa --> M2
    D4 -- "[refresh failed]" --> A8("PWA: keep the queue and ask<br/>the learner to log in again"):::pwa --> E1(("●")):::final
    D2 -- "[network error]" --> A10("PWA: mark <b>Failed</b> and<br/>wait 1, 2, 4 ... 60 s"):::pwa --> M2
    M2 --> D5{" "}
    D5 -- "[operations left]" --> M0
    D5 -- "[queue empty]" --> E9(("●")):::final
    E9 ~~~ N1["Starts when: the connection returns, the app starts with a non-empty queue, or the learner selects Retry. A 5xx answer is handled like a network error (mark Failed, retry)."]:::note
```

**Sequence diagram**

```mermaid
%%{init: {'sequence': {'wrap': true, 'width': 170, 'noteMargin': 8, 'messageMargin': 30}}}%%
sequenceDiagram
    participant W as PWA sync
    participant Q as IndexedDB queue
    participant C as SyncController
    participant S as OfflineSyncService
    participant ST as StudyService
    participant DB as PostgreSQL
    W->>Q: take up to 100 Pending or Failed operations, mark them Syncing
    opt access token expired
        W->>W: refresh the access token
    end
    W->>C: POST /api/v1/learning/sync (operations)
    alt token accepted, body readable, at most 100 operations, every operationId a UUID
        C->>S: sync(userId, operations)
        S->>S: sort by recordedAt (a future time becomes the server time)
        loop each operation
            S->>DB: SELECT sync_operations WHERE (user_id, operation_id)
            DB-->>S: stored row (with payload digest) or none
            alt receipt stored with a different digest
                S->>S: result REJECTED, code OPERATION_ID_REUSED (not stored)
            else receipt stored with the same digest (or no digest)
                S->>S: result DUPLICATE with the stored previousStatus and code
            else new operationId, a field is missing or invalid
                S->>S: result REJECTED, code VALIDATION_ERROR (not stored, checked again if sent again)
            else valid new operationId
                Note over S,DB: one transaction for this operation
                S->>ST: savePosition(mode = FURTHEST) or complete
                ST->>DB: apply the change (nothing for IGNORED or REJECTED)
                ST-->>S: APPLIED, IGNORED, or REJECTED with the code of the rule
                S->>DB: INSERT sync_operations (user_id, operation_id, result, code, digest)
                Note over S,DB: commit (same id sent twice at once: the loser re-reads the winner receipt and answers DUPLICATE or OPERATION_ID_REUSED)
                Note over S: COURSE_NOT_AVAILABLE, CONCURRENT_UPDATE and VALIDATION_ERROR are answered without a stored receipt
            end
        end
        S-->>C: results in the order sent, progress of each course touched
        C-->>W: 200 results, progress
        loop each result
            alt REJECTED, or DUPLICATE with previousStatus REJECTED
                W->>Q: mark Rejected and keep the reason to show
            else otherwise
                W->>Q: mark Synced and remove
            end
        end
    else token accepted, body unreadable, more than 100 operations, or an operationId missing or not a UUID
        C-->>W: 400 VALIDATION_ERROR or SYNC_BATCH_TOO_LARGE
        W->>Q: mark Rejected and show the error
    else access token rejected
        C-->>W: 401
        W->>W: refresh the token once and send again, or keep the queue and ask to log in again
    else network error or 5xx
        W->>Q: mark Failed, retry after 1, 2, 4 ... 60 s
    end
    Note over W,Q: while operations are left in the queue, start again from the top
```

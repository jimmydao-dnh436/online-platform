# Use Cases — Course and content 


 Every use case has a sequence diagram and an activity diagram.
Endpoints are specified in [docs/api/]

| UC | Name | Priority of its FRs | Status |
|---|---|---|---|
|UC-CRS-01 |Browse and search catalogue | Must | |
|UC-CRS-02 | View course detail | Must | |
| UC-CRS-03  | Create and edit course | Must |     |
| UC-CRS-04| Organise chapters and lessons | Must  |  |
|UC-CRS-05 | Manage lesson materials | Must |  |
|UC-CRS-06| Change course visibility | Must |    |

---

## UC-CRS-01: Browse and search catalogue




---
## UC-CRS-02: View course detail




---
## UC-CRS-03: Create and edit course

### UC-CRS-03A: Create course


|Field|Value|
|---|---|
|ID	|UC-CRS-03A|
|Name	|Create Course|
|Primary actor	|Instructor |(logged-in user with the Instructor role)|
|Goal|	Create a new course |
|Related FR	|None|
|Related US|	US-05 (placeholder)|
|Preconditions|	The user is logged in (UC-ACC-02) and has the Instructor role. At least one category has status PUBLIC|
|Trigger|The instructor selects **Create new course** |

**Main flow**

1. The instructor selects **Create new course**.
2. The system displays the course form (title, description, requirements, thumbnail URL, category, price) and the list of PUBLIC categories.
3. The instructor fills in the form and submits it.
4. The system validates the input (BR-CRS-04):
    - Title is required, at most 200 characters;
    - Description at most 10,000 characters;
    - Requirements at most 5,000 characters;
    - Thumbnail URL at most 500 characters;
        category is required;
    - rice is not negative, at most 10 integer digits and 2 decimal digits.
5. The system checks that the selected category exists and has status **PUBLIC**.
6. The system builds the course from the input and sets the category, the instructor ID (taken from the logged-in account), the status Draft and the price.
7. The system generates a unique slug from the title (BR-CRS-02).
8. The system saves the course in one transaction.
9. The system returns **201** with the new course (status **Draft**) and the page shows the course.

**Alternate and exception flows**

- 3a. The instructor cancels: nothing is saved and the system returns to the previous screen.
- 4a. The input is invalid (missing title or category, value too long, negative or malformed  price): **400 VALIDATION_FAILED** with the list of invalid fields; the instructor corrects the  form and resubmits.
- 4b. The price is empty: the system sets the price to 0 (free) and continues at step 5.
- 5a. The category does not exist: **404 CATEGORY_NOT_FOUND**.
- 5b. The category exists but is not PUBLIC: **409 CATEGORY_NOT_AVAILABLE.**
- 7a. The slug already exists: the system appends a number suffix (-2, -3, …) until it is **unique**, then continues at step 8.
- 7b. Two courses get the same slug at the same time and the unique constraint rejects one: the system generates a new suffix and retries once.
- 8a. The database save fails: the transaction is rolled back, no course is created, **500 - COURSE_CREATE_FAILED**; the instructor can retry later.

- **Note:** Any step. The user is not logged in: **401. The user is not an Instructor/ 403 - INSTRUCTOR_ONLY**.

**Postconditions**

**Success**: a course exists with status Draft, linked to the instructor and the category, with a unique slug and price (0 if not entered). It does not appear in the public catalogue until it is approved (UC-CRS-03, UC-CRS-04).

**Failure**: no course is created and no data changes.

**Activity diagram**


```mermaid
flowchart TD
    A(["Instructor selects Create new course"]) --> B["System shows form and PUBLIC categories"]
    B --> C["Instructor fills in and submits the form"]
    C --> D{"Instructor cancels?"}
    D -- yes --> Z(["Return to previous screen, nothing saved"])
    D -- no --> E{"Caller is a logged-in INSTRUCTOR?"}
    E -- no --> X1["401 or 403 INSTRUCTOR_ONLY"]
    E -- yes --> F{"Input valid?"}
    F -- no --> X2["400 VALIDATION_FAILED"]
    F -- yes --> G{"Category exists?"}
    G -- no --> X3["404 CATEGORY_NOT_FOUND"]
    G -- yes --> H{"Category is PUBLIC?"}
    H -- no --> X4["409 CATEGORY_NOT_AVAILABLE"]
    H -- yes --> I{"Price entered?"}
    I -- no --> J["Set price to 0"]
    I -- yes --> K["Use entered price"]
    J --> L["Set status DRAFT and instructor ID; generate slug from title"]
    K --> L
    L --> M{"Slug already used?"}
    M -- yes --> N["Append number suffix"]
    N --> M
    M -- no --> O["Save course in one transaction"]
    O --> P{"Save succeeded?"}
    P -- yes --> Q(["Return 201 with the new course, status DRAFT"])
    P -- no --> R{"Unique slug conflict?"}
    R -- yes --> S["Generate new suffix and retry save once"]
    S --> O
    R -- no --> X5["Rollback, 500 COURSE_CREATE_FAILED"]
```

**Sequence diagram**
```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as PWA (React)
    participant CAT as CategoryController
    participant C as InstructorCourseController
    participant U as CurrentUserProvider
    participant S as CourseService
    participant CR as CategoryRepository
    participant R as CourseRepository
    participant DB as PostgreSQL

    I->>P: select Create new course
    P->>CAT: GET /api/v1/categories (PUBLIC only)
    CAT-->>P: 200 list of PUBLIC categories
    P-->>I: show course form
    I->>P: fill in and submit form
    P->>C: POST /api/v1/instructor/courses
    C->>U: getCurrentInstructorId()
    alt not logged in or not an INSTRUCTOR
        U-->>P: 401 or 403 INSTRUCTOR_ONLY
    else authorized
        U-->>C: instructorId
    end
    C->>S: createCourse(instructorId, request)
    alt input invalid
        S-->>P: 400 VALIDATION_FAILED
    end
    S->>CR: findById(categoryId)
    alt category missing
        S-->>P: 404 CATEGORY_NOT_FOUND
    else category not PUBLIC
        S-->>P: 409 CATEGORY_NOT_AVAILABLE
    end
    S->>S: build course (status DRAFT, price default 0)
    S->>R: existsBySlug(slug)
    loop slug already used
        S->>S: append number suffix
        S->>R: existsBySlug(newSlug)
    end
    S->>R: save(course)
    R->>DB: INSERT courses
    alt unique slug conflict
        S->>S: generate new suffix, retry save once
    end
    alt save fails
        S-->>P: rollback, 500 COURSE_CREATE_FAILED
    else saved
        S-->>C: course
        C-->>P: 201 course (DRAFT)
    end
    P-->>I: show the new course
```




### UC-CRS-03B: Edit course 

|Field|Value|
|---|---|
|ID	|UC-CRS-03B|
|Name	|Edit Course Information|
|Primary actor	|Instructor |(logged-in user with the Instructor role)|
|Goal|	Modify detailed information of existing course |
|Related FR	|UC-CRS-03A|
|Related US|	US-05 (placeholder)|
|Preconditions|	The user is logged in (UC-ACC-02) and has the Instructor role. |
|Trigger|The instructor selects **''Edit course''** |

**Main Flow**
1. The instructor selects **Edit course** on one of their courses.
2. The system loads the course and checks that the caller owns it and that its status allows editing (BR-CRS-03).
3. The system displays the edit form filled with the current values (title, description, requirements, thumbnail URL, category, price) and the list of **PUBLIC** categories. Fields that are locked for the current status are shown read-only.
4. The instructor changes the information and submits the form.
5. The system validates the input with the same rules as UC-CRS-03A (BR-CRS-04).
6. If the category was changed, the system checks that the new category exists and has status **PUBLIC**.
7. The system checks that only editable fields were changed.
8. The system updates the course and sets the update time. The slug is not changed, even if the title changes. If the course was **REJECTED**, its status becomes **DRAFT**.
9. The system saves the course in one transaction.
10. The system returns **200** with the updated course and the page shows it.


**Alternate and exception flows**

- 4a. The instructor cancels: nothing is saved and the system returns to the course page.
- 5a. The input is invalid: **400 VALIDATION_FAILED** with the list of invalid fields.
- 5b. The price is empty: the system sets the price to 0 and continues at step 6.
- 6a. The new category does not exist: **404 CATEGORY_NOT_FOUND**.
- 6b. The new category exists but is not PUBLIC: **409 CATEGORY_NOT_AVAILABLE**. If the category is unchanged, this check is skipped, even if the current category is no longer PUBLIC.
- 7a. The course is **PUBLIC** or **HIDDEN** and the request changes a locked field (title, category or price): **409 FIELD_LOCKED with the field names.**
- 8a. Nothing was changed: the system saves nothing and returns **200 with the unchanged course.**
- 9a. Another update was saved first (optimistic locking): **409 COURSE_MODIFIED_CONCURRENTLY**; the instructor reloads and edits again.
- 9b. The database save fails: rollback, no change, 500 COURSE_UPDATE_FAILED.
- 2a. The course does not exist: **404 COURSE_NOT_FOUND.**
- 2b. The course belongs to another instructor: **403 COURSE_NOT_OWNED.**
- 2c. The course is PENDING_APPROVAL: **409 COURSE_LOCKED_PENDING.**
 - **Any step.** The user is not logged in: **401. The user is not an Instructor: 403 INSTRUCTOR_ONLY.**-

**Postconditions**

- **Success:**
  - The course contains the new information and its update time is changed.
  - The slug is unchanged, even if the title was changed.
  - A course that was **REJECTED** is now **DRAFT**.
  - A course that was **DRAFT**, **PUBLIC** or **HIDDEN** keeps its status. A **PUBLIC** course stays visible in the catalogue and needs **not** to be sent for approval again.
  - If nothing was changed (8a), the course and its update time are unchanged.
- **Failure:** no change is saved; the course keeps its previous information and status.

**Activity diagram**

```mermaid
flowchart TD
    A(["Instructor selects Edit course"]) --> B{"Caller is a logged-in INSTRUCTOR?"}
    B -- no --> X1["401 or 403 INSTRUCTOR_ONLY"]
    B -- yes --> C{"Course exists?"}
    C -- no --> X2["404 COURSE_NOT_FOUND"]
    C -- yes --> D{"Caller owns the course?"}
    D -- no --> X3["403 COURSE_NOT_OWNED"]
    D -- yes --> E{"Status is PENDING_APPROVAL?"}
    E -- yes --> X4["409 COURSE_LOCKED_PENDING"]
    E -- no --> F["Show edit form with current values and PUBLIC categories"]
    F --> G{"Instructor cancels?"}
    G -- yes --> Z(["Return to course page, nothing saved"])
    G -- no --> H["Instructor changes information and submits"]
    H --> I{"Input valid?"}
    I -- no --> X5["400 VALIDATION_FAILED"]
    I -- yes --> J{"Price empty?"}
    J -- yes --> K["Set price to 0"]
    J -- no --> L{"Category changed?"}
    K --> L
    L -- no --> P{"PUBLIC or HIDDEN course with locked field changed?"}
    L -- yes --> M{"New category exists?"}
    M -- no --> X6["404 CATEGORY_NOT_FOUND"]
    M -- yes --> N{"New category is PUBLIC?"}
    N -- no --> X7["409 CATEGORY_NOT_AVAILABLE"]
    N -- yes --> P
    P -- yes --> X8["409 FIELD_LOCKED with field names"]
    P -- no --> Q{"Any field changed?"}
    Q -- no --> R(["Return 200 with the unchanged course"])
    Q -- yes --> S["Apply changes; keep slug; REJECTED becomes DRAFT; set update time"]
    S --> T{"Save succeeded?"}
    T -- version conflict --> X9["409 COURSE_MODIFIED_CONCURRENTLY"]
    T -- other failure --> X10["Rollback, 500 COURSE_UPDATE_FAILED"]
    T -- yes --> U(["Return 200 with the updated course"])
```










**Sequence diagram**


```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as PWA (React)
    participant C as InstructorCourseController
    participant CAT as CategoryController
    participant S as CourseService
    participant CR as CategoryRepository
    participant R as CourseRepository
    participant DB as PostgreSQL

    I->>P: select Edit course
    P->>C: GET /api/v1/instructor/courses/{courseId}
    C->>S: getEditableCourse(instructorId, courseId)
    S->>R: findById(courseId)
    alt not logged in or not an INSTRUCTOR
        C-->>P: 401 or 403 INSTRUCTOR_ONLY
    else course missing
        S-->>P: 404 COURSE_NOT_FOUND
    else course owned by another instructor
        S-->>P: 403 COURSE_NOT_OWNED
    else course is PENDING_APPROVAL
        S-->>P: 409 COURSE_LOCKED_PENDING
    else editable
        S-->>P: 200 course
    end
    P->>CAT: GET /api/v1/categories (PUBLIC only)
    CAT-->>P: 200 list of PUBLIC categories
    P-->>I: show edit form (locked fields read-only)
    I->>P: change information and submit
    P->>C: PATCH /api/v1/instructor/courses/{courseId}
    C->>S: updateCourse(instructorId, courseId, request)
    S->>R: findById(courseId)
    alt course missing
        S-->>P: 404 COURSE_NOT_FOUND
    else course owned by another instructor
        S-->>P: 403 COURSE_NOT_OWNED
    else course is PENDING_APPROVAL
        S-->>P: 409 COURSE_LOCKED_PENDING
    end
    alt input invalid
        S-->>P: 400 VALIDATION_FAILED
    end
    S->>S: if price is empty, set price to 0
    opt category changed
        S->>CR: findById(newCategoryId)
        alt category missing
            S-->>P: 404 CATEGORY_NOT_FOUND
        else category not PUBLIC
            S-->>P: 409 CATEGORY_NOT_AVAILABLE
        end
    end
    alt locked field changed on PUBLIC or HIDDEN course
        S-->>P: 409 FIELD_LOCKED
    end
    alt no field changed
        S-->>P: 200 course (unchanged)
    end
    S->>S: apply changes (slug unchanged, REJECTED becomes DRAFT, set update time)
    S->>R: save(course)
    R->>DB: UPDATE courses (check version)
    alt version conflict
        S-->>P: 409 COURSE_MODIFIED_CONCURRENTLY
    else save fails
        S-->>P: rollback, 500 COURSE_UPDATE_FAILED
    else saved
        S-->>C: updated course
        C-->>P: 200 course
    end
    P-->>I: show the updated course
```








---
## UC-CRS-04: Organise chapters and lessons

| Field | Value |
|---|---|
| ID | UC-CRS-04 |
| Name | Organise Chapters and Lessons |
| Primary actor | Instructor (logged-in user with the Instructor role who owns the course) |
| Goal | Build and arrange the curriculum of a course: add, edit, delete and reorder chapters and lessons |
| Related FR | FR-CRS-03 *(placeholder)* |
| Related US | Us *(placeholder)* |
| Trigger | The instructor selects **Edit curriculum** on one of their courses |

**Precondition**

- The user is logged in (UC-ACC-02) and has the Instructor role.
- The course exists and was created by this instructor (UC-CRS-01).
- To change anything, the course status is not **PENDING_APPROVAL**. A course in this status can still be opened, but only for reading.

**Normal flow**

1. The instructor selects **Edit curriculum** on one of their courses.
2. The system loads the chapters of the course together with their lessons (`GET /api/v1/instructor/courses/{courseId}/sections`) and checks that the caller owns the course.
3. The system displays the chapters in order, each with its lessons in order. If the course is PENDING_APPROVAL, the curriculum is read-only.
4. The instructor chooses one action (see the table below) and submits it. Delete actions are sent only after the instructor confirms.
5. The system repeats the common checks for the request: login and role, the course exists, the caller owns it, and its status is not PENDING_APPROVAL (BR-CRS-0H).
6. The system validates the request: the input fields, or the complete order list for a reorder (BR-CRS-0E, BR-CRS-0F).
7. The system checks that the target chapter or lesson exists and belongs to this course (and to the given chapter for a lesson).
8. For a delete, the system checks that a **PUBLIC** course would still keep at least one lesson (BR-CRS-0G).
9. The system applies the change in one transaction. A new chapter or lesson is added at the end. After a delete or a reorder, positions are renumbered without gaps. Deleting a chapter also deletes its lessons and their materials (UC-CRS-05). If the course was **REJECTED**, its status becomes **DRAFT** (BR-CRS-0H).
10. The system returns the result (201 for add, 200 for edit and reorder, 204 for delete) and the page shows the updated curriculum.
11. The instructor can go back to step 4 to do another action.

| Action | Endpoint | Success | Main rules |
|---|---|---|---|
| Add chapter | `POST /api/v1/instructor/courses/{courseId}/sections` | 201 | title required, at most 200 characters; description at most 2,000 |
| Edit chapter | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}` | 200 | only sent fields change; title cannot be blank |
| Delete chapter | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}` | 204 | removes its lessons and materials |
| Reorder chapters | `PUT /api/v1/instructor/courses/{courseId}/sections/order` | 200 | body lists every chapter id of the course exactly once |
| Add lesson | `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons` | 201 | title required, at most 200 characters; description at most 5,000 |
| Edit lesson | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` | 200 | only sent fields change; title cannot be blank |
| Delete lesson | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` | 204 | removes its materials |
| Reorder lessons | `PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order` | 200 | body lists every lesson id of that chapter exactly once |

**Alternative and Exception**

- 4a. The instructor leaves the screen or declines the delete confirmation: nothing is sent and nothing is saved.
- 2a / 5a. The course does not exist: **404 COURSE_NOT_FOUND**.
- 2b / 5b. The course belongs to another instructor: **403 COURSE_NOT_OWNED**.
- 5c. The course is PENDING_APPROVAL: **409 COURSE_LOCKED_PENDING**.
- 6a. The input is invalid (blank title, value too long): **400 VALIDATION_FAILED** with the list of invalid fields.
- 6b. The order list is not valid (an id is missing, repeated, or belongs to another chapter or course): **400 INVALID_ORDER**.
- 7a. The chapter does not exist or does not belong to this course: **404 SECTION_NOT_FOUND**.
- 7b. The lesson does not exist or does not belong to this chapter: **404 LESSON_NOT_FOUND**.
- 8a. The delete would leave a PUBLIC course without any lesson: **409 COURSE_MUST_KEEP_LESSON**.
- 9a. Nothing would change (same values or same order): the system saves nothing and returns **200** with the unchanged curriculum.
- 9b. Another change was saved first (optimistic locking): **409 CURRICULUM_MODIFIED_CONCURRENTLY**; the instructor reloads and tries again.
- 9c. The database save fails: rollback, no change, **500 CURRICULUM_UPDATE_FAILED**.
- **Any step.** The user is not logged in: **401**. The user is not an Instructor: **403 INSTRUCTOR_ONLY**.

**Post condition**

- **Success:**
  - The curriculum reflects the change. Chapters of a course have positions 1 to n and lessons of a chapter have positions 1 to m, with no gaps and no duplicates.
  - A deleted chapter no longer exists, and neither do its lessons and materials.
  - A course that was **REJECTED** is now **DRAFT**. A course that was DRAFT, PUBLIC or HIDDEN keeps its status. A PUBLIC course is **not** sent for approval again.
  - If nothing changed (9a), the curriculum is unchanged.
- **Failure:** no change is saved; the curriculum and the course status stay as before.


**Activity diagram**

```mermaid
flowchart TD
    A(["Instructor selects Edit curriculum"]) --> B{"Caller is a logged-in INSTRUCTOR?"}
    B -- no --> X1["401 or 403 INSTRUCTOR_ONLY"]
    B -- yes --> C{"Course exists?"}
    C -- no --> X2["404 COURSE_NOT_FOUND"]
    C -- yes --> D{"Caller owns the course?"}
    D -- no --> X3["403 COURSE_NOT_OWNED"]
    D -- yes --> E["Show chapters and lessons in order"]
    E --> F{"Instructor chooses an action?"}
    F -- no --> Z(["Leave the curriculum, nothing saved"])
    F -- yes --> G{"Status is PENDING_APPROVAL?"}
    G -- yes --> X4["409 COURSE_LOCKED_PENDING"]
    G -- no --> H{"Which action?"}
    H -- "add or edit" --> I{"Input valid?"}
    H -- delete --> J{"Instructor confirms?"}
    H -- reorder --> K{"Order list complete and valid?"}
    I -- no --> X5["400 VALIDATION_FAILED"]
    J -- no --> Z2(["Nothing deleted"])
    K -- no --> X6["400 INVALID_ORDER"]
    I -- yes --> L{"Target chapter or lesson belongs to this course?"}
    J -- yes --> L
    K -- yes --> L
    L -- no --> X7["404 SECTION_NOT_FOUND or LESSON_NOT_FOUND"]
    L -- yes --> M{"Delete leaves a PUBLIC course without lessons?"}
    M -- yes --> X8["409 COURSE_MUST_KEEP_LESSON"]
    M -- no --> N{"Anything changed?"}
    N -- no --> R(["Return 200 with the unchanged curriculum"])
    N -- yes --> O["Apply change; new item goes last; renumber positions; REJECTED becomes DRAFT"]
    O --> P{"Save succeeded?"}
    P -- version conflict --> X9["409 CURRICULUM_MODIFIED_CONCURRENTLY"]
    P -- other failure --> X10["Rollback, 500 CURRICULUM_UPDATE_FAILED"]
    P -- yes --> U(["Return 201, 200 or 204 and show the updated curriculum"])
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as PWA (React)
    participant SC as InstructorSectionController
    participant LC as InstructorLessonController
    participant CS as CurriculumService
    participant CR as CourseRepository
    participant RP as Section and Lesson Repositories
    participant DB as PostgreSQL

    I->>P: select Edit curriculum
    P->>SC: GET /api/v1/instructor/courses/{courseId}/sections
    SC->>CS: getCurriculum(instructorId, courseId)
    CS->>CR: findById(courseId)
    alt not logged in or not an INSTRUCTOR
        SC-->>P: 401 or 403 INSTRUCTOR_ONLY
    else course missing
        CS-->>P: 404 COURSE_NOT_FOUND
    else course owned by another instructor
        CS-->>P: 403 COURSE_NOT_OWNED
    else allowed
        CS->>RP: findSectionsWithLessons(courseId)
        CS-->>P: 200 chapters with lessons (read-only if PENDING_APPROVAL)
    end
    P-->>I: show the curriculum

    I->>P: choose an action (delete is confirmed first)
    alt add chapter
        P->>SC: POST /api/v1/instructor/courses/{courseId}/sections
        SC->>CS: addSection(instructorId, courseId, request)
    else edit chapter
        P->>SC: PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}
        SC->>CS: updateSection(instructorId, courseId, sectionId, request)
    else delete chapter
        P->>SC: DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}
        SC->>CS: deleteSection(instructorId, courseId, sectionId)
    else reorder chapters
        P->>SC: PUT /api/v1/instructor/courses/{courseId}/sections/order
        SC->>CS: reorderSections(instructorId, courseId, sectionIds)
    else add lesson
        P->>LC: POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons
        LC->>CS: addLesson(instructorId, courseId, sectionId, request)
    else edit lesson
        P->>LC: PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}
        LC->>CS: updateLesson(instructorId, courseId, sectionId, lessonId, request)
    else delete lesson
        P->>LC: DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}
        LC->>CS: deleteLesson(instructorId, courseId, sectionId, lessonId)
    else reorder lessons
        P->>LC: PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order
        LC->>CS: reorderLessons(instructorId, courseId, sectionId, lessonIds)
    end

    CS->>CR: findById(courseId)
    alt course missing
        CS-->>P: 404 COURSE_NOT_FOUND
    else course owned by another instructor
        CS-->>P: 403 COURSE_NOT_OWNED
    else course is PENDING_APPROVAL
        CS-->>P: 409 COURSE_LOCKED_PENDING
    end
    alt input invalid
        CS-->>P: 400 VALIDATION_FAILED
    else order list invalid
        CS-->>P: 400 INVALID_ORDER
    end
    CS->>RP: find target chapter or lesson of this course
    alt target missing
        CS-->>P: 404 SECTION_NOT_FOUND or LESSON_NOT_FOUND
    end
    alt delete leaves a PUBLIC course without lessons
        CS-->>P: 409 COURSE_MUST_KEEP_LESSON
    end
    alt nothing changed
        CS-->>P: 200 curriculum (unchanged)
    end
    CS->>CS: apply change (new item last, renumber positions, REJECTED becomes DRAFT)
    CS->>RP: save changes (a deleted chapter removes its lessons and materials)
    RP->>DB: INSERT, UPDATE or DELETE (check version)
    alt version conflict
        CS-->>P: 409 CURRICULUM_MODIFIED_CONCURRENTLY
    else save fails
        CS-->>P: rollback, 500 CURRICULUM_UPDATE_FAILED
    else saved
        CS-->>P: 201 for add, 200 for edit or reorder, 204 for delete
    end
    P-->>I: show the updated curriculum
```







---
## UC-CRS-05:  Manage lesson materials
 


| Field | Value |
|---|---|
| ID | UC-CRS-05 |
| Name | Manage Lesson Materials |
| Primary actor | Instructor (logged-in user with the Instructor role who owns the course) |
| Goal | Attach, rename and remove the learning files (video, PDF, slides) of a lesson |
| Related FR | FR-CRS-04 *(placeholder)* |
| Related US | US-XX *(placeholder)* |
| Trigger | The instructor selects **Manage materials** on a lesson |

> The four endpoints below are **placeholders**. They are not in the team's API list yet.

**Precondition**

- The user is logged in (UC-ACC-02) and has the Instructor role.
- The course exists and was created by this instructor (UC-CRS-01).
- The lesson exists in a chapter of this course (UC-CRS-04).
- To change anything, the course status is not **PENDING_APPROVAL**.

**Normal flow**

1. The instructor selects **Manage materials** on a lesson.
2. The system loads the materials of the lesson (`GET /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials`) and checks that the caller owns the course and that the lesson exists.
3. The system displays the list of materials (title, type, size).
4. The instructor chooses **Add material**, selects a file, optionally enters a title and submits (`POST` on the same path, `multipart/form-data` with `file` and `title`).
5. The system repeats the common checks: login and role, the course exists, the caller owns it, its status is not PENDING_APPROVAL, and the lesson belongs to the given chapter and course (BR-CRS-0H).
6. The system validates the file: it is present, its type is allowed (MP4 video, PDF, PPT or PPTX slides), and its size is within the limit (video at most 500 MB, other files at most 50 MB) (BR-CRS-0I). The title is optional, at most 200 characters, and defaults to the file name.
7. The system uploads the file to Object Storage and receives its storage key.
8. The system creates the material record (lesson, title, type, size, storage key, position at the end) and saves it. If the course was **REJECTED**, its status becomes **DRAFT**.
9. The system returns **201** with the new material and the page shows the updated list.
10. The instructor can add another material or choose another action.

**Other actions**

- **Rename material:** the instructor edits the title and submits (`PATCH .../lessons/{lessonId}/materials/{materialId}`). After the common checks, the system validates the title, updates it and returns **200**.
- **Delete material:** the instructor confirms (`DELETE .../lessons/{lessonId}/materials/{materialId}`). After the common checks, the system deletes the record, removes the file from Object Storage and returns **204**.
- **Replace a file:** delete the old material and add a new one.

| Action | Endpoint (placeholder) | Success |
|---|---|---|
| List materials | `GET /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials` | 200 |
| Add material | `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials` | 201 |
| Rename material | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials/{materialId}` | 200 |
| Delete material | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials/{materialId}` | 204 |

**Alternative and Exception**

- 4a. The instructor cancels the upload or declines the delete confirmation: nothing is sent and nothing is saved.
- 2a / 5a. The course does not exist: **404 COURSE_NOT_FOUND**.
- 2b / 5b. The course belongs to another instructor: **403 COURSE_NOT_OWNED**.
- 2c / 5d. The lesson does not exist or does not belong to this chapter and course: **404 LESSON_NOT_FOUND**.
- 5c. The course is PENDING_APPROVAL (add, rename, delete): **409 COURSE_LOCKED_PENDING**.
- 6a. No file was sent: **400 FILE_REQUIRED**.
- 6b. The file type is not allowed: **415 UNSUPPORTED_FILE_TYPE**.
- 6c. The file is larger than the limit: **413 FILE_TOO_LARGE**.
- 6d. The title is invalid (too long, or blank on rename): **400 VALIDATION_FAILED**.
- 7a. Object Storage is not available: nothing is saved, **503 STORAGE_UNAVAILABLE**; the instructor can try again later.
- 8a. The database save fails after the file was uploaded: the system removes the uploaded file, no material is created, **500 MATERIAL_SAVE_FAILED**.
- R1. Rename or delete: the material does not exist in this lesson: **404 MATERIAL_NOT_FOUND**.
- D1. Delete: the record is deleted but the file cannot be removed from Object Storage: the system still returns **204** and marks the file for later cleanup.
- D2. Delete: the database delete fails: rollback, the material stays, **500 MATERIAL_DELETE_FAILED**.
- **Any step.** The user is not logged in: **401**. The user is not an Instructor: **403 INSTRUCTOR_ONLY**.

**Post condition**

- **Success:**
  - Add: a material record exists for the lesson and its file is stored in Object Storage.
  - Rename: the material has the new title; the file is unchanged.
  - Delete: the material record and its file no longer exist (or the file is marked for cleanup).
  - A course that was **REJECTED** is now **DRAFT**. A course that was DRAFT, PUBLIC or HIDDEN keeps its status. A PUBLIC course is **not** sent for approval again.
- **Failure:** no material record is created, changed or deleted, and no uploaded file is left in Object Storage.




**Activity diagram**

```mermaid
flowchart TD
    A(["Instructor selects Manage materials on a lesson"]) --> B{"Caller is a logged-in INSTRUCTOR?"}
    B -- no --> X1["401 or 403 INSTRUCTOR_ONLY"]
    B -- yes --> C{"Course exists?"}
    C -- no --> X2["404 COURSE_NOT_FOUND"]
    C -- yes --> D{"Caller owns the course?"}
    D -- no --> X3["403 COURSE_NOT_OWNED"]
    D -- yes --> E{"Lesson belongs to this chapter and course?"}
    E -- no --> X4["404 LESSON_NOT_FOUND"]
    E -- yes --> F["Show the list of materials"]
    F --> G{"Instructor chooses an action?"}
    G -- no --> Z(["Leave the screen, nothing saved"])
    G -- yes --> H{"Status is PENDING_APPROVAL?"}
    H -- yes --> X5["409 COURSE_LOCKED_PENDING"]
    H -- no --> I{"Which action?"}
    I -- add --> J{"File present?"}
    J -- no --> X6["400 FILE_REQUIRED"]
    J -- yes --> K{"File type allowed?"}
    K -- no --> X7["415 UNSUPPORTED_FILE_TYPE"]
    K -- yes --> L{"File size within the limit?"}
    L -- no --> X8["413 FILE_TOO_LARGE"]
    L -- yes --> M{"Title valid?"}
    M -- no --> X9["400 VALIDATION_FAILED"]
    M -- yes --> N["Upload the file to Object Storage"]
    N --> O{"Upload succeeded?"}
    O -- no --> X10["503 STORAGE_UNAVAILABLE"]
    O -- yes --> Q["Create the material record; REJECTED becomes DRAFT"]
    Q --> S{"Record saved?"}
    S -- no --> T["Delete the uploaded file"]
    T --> X11["500 MATERIAL_SAVE_FAILED"]
    S -- yes --> U(["Return 201 with the new material"])
    I -- rename --> V{"Material exists in this lesson?"}
    V -- no --> X12["404 MATERIAL_NOT_FOUND"]
    V -- yes --> W{"New title valid?"}
    W -- no --> X9
    W -- yes --> Y["Update the title; REJECTED becomes DRAFT"]
    Y --> Y2(["Return 200 with the updated material"])
    I -- delete --> AA{"Instructor confirms?"}
    AA -- no --> Z2(["Nothing deleted"])
    AA -- yes --> AB{"Material exists in this lesson?"}
    AB -- no --> X12
    AB -- yes --> AC["Delete the record; REJECTED becomes DRAFT"]
    AC --> AD{"Delete succeeded?"}
    AD -- no --> X13["Rollback, 500 MATERIAL_DELETE_FAILED"]
    AD -- yes --> AE["Remove the file from Object Storage; if it fails, mark it for cleanup"]
    AE --> AF(["Return 204"])
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as PWA (React)
    participant MC as InstructorMaterialController
    participant MS as MaterialService
    participant CR as CourseRepository
    participant LR as LessonRepository
    participant MR as MaterialRepository
    participant ST as Object Storage
    participant DB as PostgreSQL

    I->>P: select Manage materials on a lesson
    P->>MC: GET /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials
    MC->>MS: listMaterials(instructorId, courseId, sectionId, lessonId)
    MS->>CR: findById(courseId)
    MS->>LR: findInSection(lessonId, sectionId)
    alt not logged in or not an INSTRUCTOR
        MC-->>P: 401 or 403 INSTRUCTOR_ONLY
    else course missing
        MS-->>P: 404 COURSE_NOT_FOUND
    else course owned by another instructor
        MS-->>P: 403 COURSE_NOT_OWNED
    else lesson missing
        MS-->>P: 404 LESSON_NOT_FOUND
    else allowed
        MS->>MR: findByLesson(lessonId)
        MS-->>P: 200 materials
    end
    P-->>I: show the list of materials

    I->>P: choose an action (delete is confirmed first)
    alt add material
        P->>MC: POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials (multipart: file, title)
        MC->>MS: addMaterial(instructorId, courseId, sectionId, lessonId, file, title)
    else rename material
        P->>MC: PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials/{materialId}
        MC->>MS: renameMaterial(instructorId, courseId, sectionId, lessonId, materialId, title)
    else delete material
        P->>MC: DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials/{materialId}
        MC->>MS: deleteMaterial(instructorId, courseId, sectionId, lessonId, materialId)
    end

    MS->>CR: findById(courseId)
    MS->>LR: findInSection(lessonId, sectionId)
    alt course missing
        MS-->>P: 404 COURSE_NOT_FOUND
    else course owned by another instructor
        MS-->>P: 403 COURSE_NOT_OWNED
    else course is PENDING_APPROVAL
        MS-->>P: 409 COURSE_LOCKED_PENDING
    else lesson missing
        MS-->>P: 404 LESSON_NOT_FOUND
    end

    alt add material
        alt no file
            MS-->>P: 400 FILE_REQUIRED
        else file type not allowed
            MS-->>P: 415 UNSUPPORTED_FILE_TYPE
        else file too large
            MS-->>P: 413 FILE_TOO_LARGE
        else title invalid
            MS-->>P: 400 VALIDATION_FAILED
        end
        MS->>ST: upload(file)
        alt storage not available
            MS-->>P: 503 STORAGE_UNAVAILABLE
        else uploaded
            ST-->>MS: storageKey
        end
        MS->>MR: save(material)
        MR->>DB: INSERT materials
        alt save fails
            MS->>ST: delete(storageKey)
            MS-->>P: 500 MATERIAL_SAVE_FAILED
        else saved
            MS-->>P: 201 material
        end
    else rename material
        MS->>MR: findByIdAndLesson(materialId, lessonId)
        alt material missing
            MS-->>P: 404 MATERIAL_NOT_FOUND
        else title invalid
            MS-->>P: 400 VALIDATION_FAILED
        else valid
            MS->>MR: save(material with new title)
            MR->>DB: UPDATE materials
            MS-->>P: 200 material
        end
    else delete material
        MS->>MR: findByIdAndLesson(materialId, lessonId)
        alt material missing
            MS-->>P: 404 MATERIAL_NOT_FOUND
        else found
            MS->>MR: delete(material)
            MR->>DB: DELETE materials
            alt delete fails
                MS-->>P: rollback, 500 MATERIAL_DELETE_FAILED
            else deleted
                MS->>ST: delete(storageKey)
                alt storage delete fails
                    MS->>MS: mark file for later cleanup
                end
                MS-->>P: 204
            end
        end
    end
    P-->>I: show the updated list of materials
```






 

---
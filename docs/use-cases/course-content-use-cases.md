# Use Cases — Course and content

> **Aligned with the source on 2026-12-12.** The course implementation uses category PUBLIC/PRIVATE instead of category deletion, requires `expectedVersion` for course metadata and visibility PATCH, checks permissions (`course:create`, `course:update`, `course:content:update`, `course:visibility`, `course:team:manage`) instead of a plain owner test, and locks structural and material edits (409 `COURSE_CONTENT_LOCKED`) unless the course is DRAFT. Updated on 2026-12-23 for the private-category, teaching-assistant and lesson-delete rules. Check the [current API map](../final/ARCHITECTURE_AND_API.md) before presenting a diagram as implemented behavior.


Every use case has a sequence diagram and an activity diagram.
Endpoints are specified in [docs/api/API_REFERENCE.md](../api/API_REFERENCE.md) (module course).

**Authorisation in this module.** The course owner holds the course role `COURSE_ADMIN` (derived from `courses.instructor_id`) and is the only user who holds `course:update`, `course:content:update`, `course:visibility` and `course:team:manage`. A teaching assistant (`INSTRUCTOR`, a row in `course_team_members`) holds none of them and receives **403 COURSE_FORBIDDEN** on every change; it holds `course:content:read`, so it may read the chapters, lessons and lesson material of the courses it assists (`GET /api/v1/instructor/assisted-courses` lists them). The owner adds an assistant by account id, exact email or username; a learner of the course, including one who completed it, cannot be added (**409 TEAM_USER_ENROLLED**). Creating a course needs the platform authority `course:create` (every account has it); a caller without it receives **403 ACCESS_DENIED**. A missing, invalid or expired token gets **401** with an empty body from Spring Security (the Problem Details code `UNAUTHENTICATED` appears only when the token subject is not a UUID). Wherever this document says "401 (no valid token)" it means this 401.

| UC | Name | Priority of its FRs | Status |
|---|---|---|---|
|UC-CRS-01 |Browse and search catalogue | Must | |
|UC-CRS-02 | View course detail | Must | |
| UC-CRS-03  | Create and edit course | Must |     |
| UC-CRS-04| Organise chapters and lessons | Must  |  |
|UC-CRS-05 | Manage lesson materials | Must |  |
|UC-CRS-06| Change course visibility | Must |    |

**Implemented but without a use case here:** category administration (`POST /api/v1/categories/add`, `PATCH /api/v1/categories/{categoryId}/visibility`, `GET /api/v1/admin/categories`; authority `category:manage`, ADMIN only; each change writes an audit entry), and course team management (`GET/POST /api/v1/instructor/courses/{courseId}/team`, `PATCH/DELETE .../team/{userId}`; permission `course:team:manage`, owner only, at most 20 members by default). See API_REFERENCE.md.

---

## UC-CRS-01: Browse and search catalogue

| Field | Value |
|---|---|
| ID | UC-CRS-01 |
| Name | Browse and Search Catalogue |
| Primary actor | Visitor or Learner (no login required) |
| Goal | Find published courses by keyword, category and level, sort the results and move through pages |
| Related FR | FR-CRS-01, FR-CRS-02, FR-CRS-03 (Could) |
| Related US | US-04 |
| Preconditions | None. The catalogue is public and contains only courses with status **PUBLISHED**. |
| Trigger | The user opens the catalogue, or changes a keyword, filter, sort option or page |

**Main flow**

1. The user opens the catalogue. The client loads the filter options with `GET /api/v1/categories`, which returns every category with status **PUBLIC**, sorted by title.
2. The user enters a keyword, or chooses a category, level, sort option or page.
3. The client sends `GET /api/v1/courses` with the optional parameters `keyword`, `categoryId`, `level`, `sort`, `page` and `size`.
4. The system applies the defaults and limits: `sort=NEWEST`, `page=0`, `size=20`; a negative page becomes 0, a size below 1 becomes 20 and a size above 50 is capped at 50.
5. The system queries only courses with status **PUBLISHED**. `keyword` matches the title or description case-insensitively (`%`, `_` and `\` are matched literally), `categoryId` and `level` filter the result and `sort` defines the order (`NEWEST` = `publishedAt` descending, `LATEST` = `publishedAt` ascending, then id). A published course in a PRIVATE category is left out.
6. The system maps each course to a `CourseSummary` (id, slug, title, thumbnail URL, category name and level) and builds the page metadata (size, page number, total elements and total pages).
7. The system returns **200** with the course page.
8. The client renders the category options, the course cards and the pagination controls. Selecting a card starts UC-CRS-02.
9. The user can change the keyword, filter, sort option or page and repeat from step 3.

**Query parameters**

| Parameter | Type | Default | Description |
|---|---|---|---|
| `keyword` | string | — | Search in title and description, case-insensitive. |
| `categoryId` | UUID | — | Only courses in this category; the id comes from `GET /api/v1/categories`. |
| `level` | enum | — | `BEGINNER`, `INTERMEDIATE` or `ADVANCED`. |
| `sort` | enum | `NEWEST` | `NEWEST` (most recently published first) or `LATEST` (earliest published first). |
| `page` | int | `0` | Page number, 0-based. |
| `size` | int | `20` | Page size, from 1 to 50. |

**Alternate and exception flows**

- 1a. The category request fails: the client keeps the category options it already has and the catalogue remains usable.
- 1b. No category is **PUBLIC**: the category filter shows an empty list; the keyword and level filters still work.
- 3a. A parameter is omitted: its default is used and no error is returned.
- 3b. `page` is negative: the system uses page 0. `size` is below 1 or above 50: the system uses 20 or 50 respectively.
- 5a. No course matches: the system returns **200** with an empty `content` list and `totalElements = 0`; the page shows an empty state.
- 5b. `categoryId` does not exist: the filter returns no course; this is not an error.
- 5c. A query value is malformed (for example a `categoryId`, page or size that is not a UUID or integer, or an unknown `level` or `sort`): **400 VALIDATION_ERROR**.
- **Any step.** No authentication is required. A missing or expired token does not block access to the catalogue or the category list.

**Postconditions**

- **Success:** the requested page of published courses is displayed with the active filters and pagination; no data is changed.
- **Empty result:** the page shows an empty state and a way to clear the filters.
- **Failure:** no data is changed; the page shows the error and keeps the previous result when possible.

**Activity diagram**

```mermaid
flowchart TD
    A(["User opens the catalogue or changes a search condition"]) --> B["Load PUBLIC categories: GET /api/v1/categories"]
    B --> C{"Category list loaded?"}
    C -- no --> D["Keep the previous category options"]
    C -- yes --> E["Show PUBLIC categories sorted by title"]
    D --> F["Build the query: keyword, categoryId, level, sort, page, size"]
    E --> F
    F --> G{"Query values valid?"}
    G -- no --> X1["400 VALIDATION_ERROR"]
    G -- yes --> H["Apply defaults and limits: sort NEWEST, page 0 or greater, size 1 to 50"]
    H --> I["Query courses with status PUBLISHED"]
    I --> J{"Any matching course?"}
    J -- no --> K(["Return 200 with empty content"])
    J -- yes --> L["Map courses to CourseSummary and build page metadata"]
    L --> M(["Return 200 with content and page"])
    K --> N["Show the empty state"]
    M --> O["Render category options, course cards and pagination"]
    O --> P{"User selects a course?"}
    P -- yes --> Q(["Start UC-CRS-02 View course detail"])
    P -- no --> R(["Change the search condition and search again"])
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor U as Visitor / Learner
    participant P as PWA (React)
    participant CAT as CategoryController
    participant CS as CategoryService
    participant C as CatalogController
    participant S as CatalogService
    participant DB as PostgreSQL

    U->>P: open the catalogue
    P->>CAT: GET /api/v1/categories
    CAT->>CS: listCategories()
    CS->>DB: findAllByStatusOrderByTitleAsc(PUBLIC)
    DB-->>CS: List[Category]
    CS-->>CAT: List[CategoryResponse]
    CAT-->>P: 200 list of PUBLIC categories
    P-->>U: show the category filter
    U->>P: enter a keyword and/or choose filters
    P->>C: GET /api/v1/courses?keyword=&categoryId=&level=&sort=&page=&size=
    alt malformed query parameter
        C-->>P: 400 VALIDATION_ERROR
    else valid query
        C->>S: search(filter, sort, page, size)
        S->>S: apply defaults and limits<br/>page >= 0, size between 1 and 50
        S->>DB: findAll(byFilter(filter, PUBLISHED), pageable)
        Note over S,DB: Only PUBLISHED courses<br/>categoryId is a UUID, sort order then id ASC
        DB-->>S: Page[Course]
        S->>S: map Course to CourseSummary
        S-->>C: PageResponse[CourseSummary]
        C-->>P: 200 OK (content + page)
        P-->>U: render course cards and pagination
        opt no matching course
            P-->>U: show the empty state
        end
    end
    opt user selects a course
        U->>P: select a course card
        P-->>U: start UC-CRS-02 View course detail
    end
```

---
## UC-CRS-02: View course detail

| Field | Value |
|---|---|
| ID | UC-CRS-02 |
| Name | View Course Detail |
| Primary actor | Visitor or Learner (no login required) |
| Goal | View the public information and curriculum of a published course before enrolling or studying |
| Related FR | FR-CRS-04 |
| Related US | US-04 |
| Preconditions | The course exists with status **PUBLISHED**. The catalogue is public. |
| Trigger | The user selects a course card in the catalogue or opens a course URL with its slug |

**Main flow**

1. The user selects a course card or opens the course URL.
2. The client sends `GET /api/v1/courses/{slug}`.
3. The system looks up the course by slug and status **PUBLISHED**.
4. If the course does not exist or is not published, the system returns **404 COURSE_NOT_FOUND** and the page shows a not-found state.
5. The system loads the course chapters ordered by position and the lessons ordered by chapter position, then by lesson position.
6. The system groups the lessons under their chapters and builds a `CourseDetail` with the course overview, category, level, status, instructor, publication time, update time and the ordered syllabus.
7. The system omits `contentUrl` and `content` from every lesson, so the public response never exposes learning material.
8. The system returns **200** with the course detail.
9. The page renders the course overview and syllabus. The user can enrol (UC-LRN-01) or return to the catalogue (UC-CRS-01).

**Response fields**

| Group | Fields |
|---|---|
| Course | `id`, `slug`, `title`, `subTitle` (capital T), `thumbnailUrl`, `description`, `requirements`, `categorySlug`, `categoryName`, `level`, `status` (always `PUBLISHED`), `instructorId`, `instructorName` (null when the account was deleted), `publishedAt`, `updatedAt` |
| Chapter | `id`, `title`, `description`, `position` |
| Lesson (public) | `id`, `title`, `description`, `contentType`, `durationSeconds`, `position` |

**Alternate and exception flows**

- 3a. No course has this slug, its status is `DRAFT` or `HIDDEN`, or its category is PRIVATE: **404 COURSE_NOT_FOUND**. A hidden course is not reachable through this public endpoint; enrolled learners can still read its outline and progress through the Learning module, but cannot open lessons (403 `COURSE_NOT_AVAILABLE`).
- 3b. The course was published when the catalogue was loaded but is hidden before the detail request: the request returns **404 COURSE_NOT_FOUND**.
- 5a. The course has no chapter: the system returns **200** with an empty `sections` list.
- 5b. A chapter has no lesson: the chapter is returned with an empty `lessons` list.
- 7a. A lesson has material: the material fields are still omitted from the public response.
- 9a. The user selects **Enrol** while not logged in: the user is redirected to login (UC-ACC-02) and then continues with UC-LRN-01.
- **Any step.** No authentication is required. A missing or expired token does not block access to the public detail.

**Postconditions**

- **Success:** the course overview and ordered syllabus are displayed; no data is changed.
- **Failure:** no data is changed; the page shows the not-found or error state and no material is exposed.
- **Next step:** an eligible learner can start UC-LRN-01, or the user can return to UC-CRS-01.

**Activity diagram**

```mermaid
flowchart TD
    A(["User selects a course or opens a course URL"]) --> B["Read slug from the path"]
    B --> C["Find the course by slug with status PUBLISHED"]
    C --> D{"Course exists and is PUBLISHED?"}
    D -- no --> X1["404 COURSE_NOT_FOUND"]
    D -- yes --> E["Load chapters ordered by position"]
    E --> F["Load lessons ordered by chapter position, then lesson position"]
    F --> G["Build CourseDetail and group lessons under chapters"]
    G --> H["Omit contentUrl and content from lessons"]
    H --> I{"Any chapter or lesson?"}
    I -- no --> J(["Return 200 with empty sections"])
    I -- yes --> K(["Return 200 with course detail and syllabus"])
    J --> L["Show the overview and an empty syllabus"]
    K --> M["Show the overview and syllabus"]
    M --> N{"User selects Enrol?"}
    N -- yes --> O(["Start UC-LRN-01 Enrol in a course"])
    N -- no --> P(["Return to the catalogue UC-CRS-01"])
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor U as Visitor / Learner
    participant P as PWA (React)
    participant C as CatalogController
    participant S as CatalogService
    participant DB as PostgreSQL

    U->>P: select a course card or open a course URL
    P->>C: GET /api/v1/courses/{slug}
    C->>S: getPublicBySlug(slug)
    S->>DB: findBySlugAndStatus(slug, PUBLISHED)
    DB-->>S: Optional[Course]
    alt course does not exist or is not PUBLISHED
        S-->>P: 404 COURSE_NOT_FOUND
        P-->>U: show the not-found state
    else published
        S->>DB: findByCourseIdOrderByPositionAsc(course.id)
        DB-->>S: List[Section]
        S->>DB: findForCourse(course.id)
        DB-->>S: List[Lesson] (section.position, lesson.position)
        S->>S: build CourseDetail, group lessons by chapter<br/>omit contentUrl and content
        S-->>C: CourseDetail
        C-->>P: 200 OK
        P-->>U: render the course overview and syllabus
        opt no chapter or no lesson
            P-->>U: show an empty syllabus
        end
    end
    opt user selects Enrol
        U->>P: select Enrol
        P-->>U: start UC-LRN-01 Enrol in a course
    end
```

---
## UC-CRS-03: Create and edit course

### UC-CRS-03A: Create course


|Field|Value|
|---|---|
|ID	|UC-CRS-03A|
|Name	|Create Course|
|Primary actor |Instructor (authenticated user holding the authority `course:create`, which every account has)|
|Goal |Create a new course |
|Related FR |FR-CRS-05|
|Related US |US-05|
|Preconditions |The user is logged in (UC-ACC-02) and holds `course:create`. At least one category has status **PUBLIC**. |
|Trigger|The instructor selects **Create new course** |

**Main flow**

1. The instructor selects **Create new course**.
2. The system displays the course form (title, subtitle, description, requirements, thumbnail URL, category, level) and the list of PUBLIC categories.
3. The instructor fills in the form and submits it.
4. The system validates the input (BR-CRS-04):
    - Title is required, at most 200 characters;
    - Subtitle at most 200 characters;
    - Description at most 10,000 characters;
    - Requirements at most 5,000 characters;
    - Thumbnail URL at most 500 characters and, when not blank, an absolute `http` or `https` URL with a host, no user info and a port of at most 65535 (a blank value is stored as empty);
    - Category is required;
    - Level is required and must be `BEGINNER`, `INTERMEDIATE` or `ADVANCED`.
5. The system checks that the selected category exists and has status **PUBLIC** (the category row is read with `FOR SHARE`, so an administrator cannot make it PRIVATE during the save).
6. The system builds the course from the input and sets the category, the instructor ID (taken from the logged-in account), the status **DRAFT** and the level.
7. The system generates a unique slug from the title (BR-CRS-02).
8. The system saves the course in one transaction (version 0, `hiddenByAdmin` false).
9. The system returns **201** with a `Location` header and the new course (status **DRAFT**) and the page shows the course.

**Alternate and exception flows**

- 3a. The instructor cancels: nothing is saved and the system returns to the previous screen.
- 4a. The input is invalid (missing title, category or level, value too long, a thumbnail URL that is not http or https): **400 VALIDATION_ERROR** with an `errors` map of invalid fields (for example `errors.thumbnailUrl`); the instructor corrects the form and resubmits.
- 5a. The category does not exist: **404 CATEGORY_NOT_FOUND**.
- 5b. The category exists but is not **PUBLIC**: **400 VALIDATION_ERROR** with `errors.categoryId` = "Category is not available".
- 7a. The slug already exists: the system appends a number suffix (-2, -3, …) until it is unique, then continues at step 8.
- 8a. A concurrent request inserted the same slug first (unique key `uk_courses_slug`): **409 SLUG_CONFLICT**; the instructor can retry. Another integrity violation ends as **409 CONCURRENT_UPDATE**. Any other database failure: the transaction is rolled back, no course is created, **500 Internal Server Error**.
- **Any step.** The caller lacks the authority `course:create`: **403 ACCESS_DENIED**.
- **Any step.** The user is not logged in: **401**.

**Postconditions**

**Success**: a course exists with status **DRAFT**, linked to the instructor and the category, with a unique slug and a level. It does not appear in the public catalogue until it is published (UC-CRS-06).

**Failure**: no course is created and no data changes.

**Activity diagram**


```mermaid
flowchart TD
    A(["Instructor selects Create new course"]) --> B["System shows form and PUBLIC categories"]
    B --> C["Instructor fills in and submits the form"]
    C --> D{"Instructor cancels?"}
    D -- yes --> Z(["Return to previous screen, nothing saved"])
    D -- no --> E{"Caller authenticated and holds course:create?"}
    E -- no --> X1["401 (no valid token) or 403 ACCESS_DENIED"]
    E -- yes --> F{"Input valid?"}
    F -- no --> X2["400 VALIDATION_ERROR"]
    F -- yes --> G{"Category exists?"}
    G -- no --> X3["404 CATEGORY_NOT_FOUND"]
    G -- yes --> H{"Category is PUBLIC?"}
    H -- no --> X4["400 VALIDATION_ERROR (errors.categoryId)"]
    H -- yes --> L["Set status DRAFT, instructor ID and level; generate slug from title"]
    L --> M{"Slug already used?"}
    M -- yes --> N["Append number suffix"]
    N --> M
    M -- no --> O["Save course in one transaction"]
    O --> P{"Save succeeded?"}
    P -- yes --> Q(["Return 201 with the new course, status DRAFT"])
    P -- same slug inserted concurrently --> X6["409 SLUG_CONFLICT"]
    P -- no --> X5["Rollback, 500 Internal Server Error"]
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
    C->>U: requireUserId(request)<br/>(@PreAuthorize course:create)
    alt not logged in
        U-->>P: 401 (no valid token)
    else lacks course:create
        U-->>P: 403 ACCESS_DENIED
    else authenticated
        U-->>C: userId
    end
    C->>S: createCourse(userId, request)
    alt input invalid
        S-->>P: 400 VALIDATION_ERROR
    end
    S->>CR: findByIdForShare(categoryId)
    alt category missing
        S-->>P: 404 CATEGORY_NOT_FOUND
    else category not PUBLIC
        S-->>P: 400 VALIDATION_ERROR (errors.categoryId)
    end
    S->>S: build course (status DRAFT, level from request)
    S->>R: existsBySlug(slug)
    loop slug already used
        S->>S: append number suffix
        S->>R: existsBySlug(newSlug)
    end
    S->>R: save(course)
    R->>DB: INSERT courses
    alt unique slug violated by a concurrent insert
        S-->>P: 409 SLUG_CONFLICT
    else save fails
        S-->>P: rollback, 500 Internal Server Error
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
|Primary actor |Instructor (authenticated user who owns the course, i.e. holds `course:update` in it)|
|Goal |Modify detailed information of an existing course |
|Related FR |FR-CRS-06|
|Related US |US-05|
|Preconditions |The user is logged in (UC-ACC-02) and owns the course. The course may have any status (DRAFT, PUBLISHED, HIDDEN, including hidden by an administrator). |
|Trigger |The instructor selects **Edit course** |

**Main flow**
1. The instructor selects **Edit course** on one of their courses.
2. The system loads the course and checks that the caller holds `course:update` in it, which only the owner does (BR-CRS-03).
3. The system displays the edit form filled with the current values (title, subtitle, description, requirements, thumbnail URL, category, level) and the list of **PUBLIC** categories. The response carries the course `version`, which the client keeps.
4. The instructor changes the information and submits the form together with `expectedVersion` (the `version` it loaded).
5. The system validates the input with the same rules as UC-CRS-03A (BR-CRS-04); `expectedVersion` is required and a provided title must not be blank.
6. The system locks the course row (`FOR UPDATE`), checks the permission again and compares `expectedVersion` with the stored `version`.
7. If the category was changed, the system checks that the new category exists and has status **PUBLIC**. Sending the current category again is always accepted, even if it is now PRIVATE.
8. The system applies the provided fields: a null field keeps the current value, an empty string clears a nullable text field, and the slug never changes.
9. The system sets the update time, increments `version` and saves the course in one transaction.
10. The system returns **200** with the updated course (new `version`) and the page shows it.


**Alternate and exception flows**

- 4a. The instructor cancels: nothing is saved and the system returns to the course page.
- 5a. The input is invalid (including a missing `expectedVersion` or a thumbnail URL that is not http or https): **400 VALIDATION_ERROR** with an `errors` map of invalid fields.
- 6a. `expectedVersion` differs from the stored `version`: **409 COURSE_VERSION_CONFLICT**; the instructor reloads and edits again.
- 7a. The new category does not exist: **404 CATEGORY_NOT_FOUND**.
- 7b. The new category exists but is not **PUBLIC**: **400 VALIDATION_ERROR** with `errors.categoryId` = "Category is not available". If the category is unchanged, this check is skipped.
- 8a. Nothing was changed: the update is a no-op and the system returns **200** with the unchanged course.
- 9a. The optimistic lock fails when the row is flushed: **409 COURSE_VERSION_CONFLICT**.
- 9b. The database save fails: rollback, no change, **500 Internal Server Error**.
- 2a. The course does not exist: **404 COURSE_NOT_FOUND**.
- 2b. The course belongs to another instructor: **403 COURSE_FORBIDDEN**.
- **Any step.** The user is not logged in: **401**.

**Postconditions**

- **Success:**
  - The course contains the new information and its update time is changed.
  - The slug is unchanged, even if the title was changed.
  - The course keeps its status: **DRAFT**, **PUBLISHED** or **HIDDEN**. A **PUBLISHED** course stays visible in the catalogue; no approval step is required.
  - If nothing was changed (7a), the course and its update time are unchanged.

- **Failure:** no change is saved; the course keeps its previous information and status.

**Activity diagram**

```mermaid
flowchart TD
    A(["Instructor selects Edit course"]) --> B{"Caller authenticated?"}
    B -- no --> X1["401 (no valid token)"]
    B -- yes --> C{"Course exists?"}
    C -- no --> X2["404 COURSE_NOT_FOUND"]
    C -- yes --> D{"Caller owns the course?"}
    D -- no --> X3["403 COURSE_FORBIDDEN (not the owner)"]
    D -- yes --> E["Show edit form with current values, version and PUBLIC categories"]
    E --> F{"Instructor cancels?"}
    F -- yes --> Z(["Return to course page, nothing saved"])
    F -- no --> G["Instructor changes information and submits"]
    G --> H{"Input valid (expectedVersion present)?"}
    H -- no --> X4["400 VALIDATION_ERROR"]
    H -- yes --> V{"expectedVersion equals stored version?"}
    V -- no --> X9["409 COURSE_VERSION_CONFLICT"]
    V -- yes --> I{"Category changed?"}
    I -- no --> M["Apply changes; keep slug"]
    I -- yes --> J{"New category exists?"}
    J -- no --> X5["404 CATEGORY_NOT_FOUND"]
    J -- yes --> K{"New category is PUBLIC?"}
    K -- no --> X6["400 VALIDATION_ERROR (errors.categoryId)"]
    K -- yes --> M
    M --> N{"Any field changed?"}
    N -- no --> R(["Return 200 with the unchanged course"])
    N -- yes --> O["Set update time and save"]
    O --> P{"Save succeeded?"}
    P -- concurrent update --> X7["409 COURSE_VERSION_CONFLICT"]
    P -- other failure --> X8["Rollback, 500 Internal Server Error"]
    P -- yes --> U(["Return 200 with the updated course"])
```


**Sequence diagram**


```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as PWA (React)
    participant C as InstructorCourseController
    participant U as CurrentUserProvider
    participant S as CourseService
    participant A as CourseAccess
    participant CAT as CategoryController
    participant CR as CategoryRepository
    participant R as CourseRepository
    participant DB as PostgreSQL

    I->>P: select Edit course
    P->>C: GET /api/v1/instructor/courses/{courseId}
    C->>U: requireUserId(request)
    alt not logged in
        U-->>P: 401 (no valid token)
    else authenticated
        U-->>C: userId
    end
    C->>S: getCourse(userId, courseId)
    S->>A: requirePermission(courseId, userId, course:update)
    A->>R: findById(courseId)
    R-->>A: Optional[Course]
    alt course missing
        A-->>P: 404 COURSE_NOT_FOUND
    else caller is not the owner
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S-->>C: CourseResponse
    C-->>P: 200 course
    P->>CAT: GET /api/v1/categories (PUBLIC only)
    CAT-->>P: 200 list of PUBLIC categories
    P-->>I: show edit form
    I->>P: change information and submit
    P->>C: PATCH /api/v1/instructor/courses/{courseId}
    C->>S: updateCourse(userId, courseId, request incl. expectedVersion)
    S->>A: requirePermissionForUpdate(courseId, userId, course:update)<br/>(SELECT ... FOR UPDATE)
    A->>R: findByIdForUpdate(courseId)
    alt course missing
        A-->>P: 404 COURSE_NOT_FOUND
    else caller is not the owner
        A-->>P: 403 COURSE_FORBIDDEN
    end
    alt input invalid
        S-->>P: 400 VALIDATION_ERROR
    end
    opt category changed
        S->>CR: findById(categoryId)
        alt category missing
            S-->>P: 404 CATEGORY_NOT_FOUND
        else category not PUBLIC
            S-->>P: 400 VALIDATION_ERROR (errors.categoryId)
        end
    end
    S->>S: apply fields (null keeps current, empty string clears)<br/>keep slug, set update time
    S->>R: save(course)
    R->>DB: UPDATE courses
    alt stale expectedVersion or optimistic lock failure
        S-->>P: 409 COURSE_VERSION_CONFLICT
    else save fails
        S-->>P: rollback, 500 Internal Server Error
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
| Primary actor | Instructor (authenticated user who owns the course, i.e. holds `course:content:update` in it) |
| Goal | Build and arrange the curriculum of a course: add, edit, delete and reorder chapters and lessons |
| Related FR | FR-CRS-07 |
| Related US | US-05 |
| Trigger | The instructor selects **Edit curriculum** on one of their courses |

**Precondition**

- The user is logged in (UC-ACC-02).
- The course exists and belongs to this instructor (UC-CRS-01).
- To add, edit, delete or reorder, the course status is **DRAFT**. Once the course is PUBLISHED or HIDDEN, the structure is frozen (409 `COURSE_CONTENT_LOCKED`); listing the curriculum still works in any status.

**Normal flow**

1. The instructor selects **Edit curriculum** on one of their courses.
2. The system loads the chapters of the course together with their lessons, including the lesson material (`GET /api/v1/instructor/courses/{courseId}/sections`), and checks that the caller holds `course:content:read` (the owner or a teaching assistant).
3. The system displays the chapters in order, each with its lessons in order.
4. The instructor chooses one action (see the table below) and submits it. Delete actions are sent only after the instructor confirms.
5. The system repeats the common checks for the request: login, the course exists, the caller owns it and the course is DRAFT. The input body is validated when it is bound, before these checks. For a write, the course row is locked (`FOR UPDATE`) first.
6. The system validates the request: the input fields, or the complete order list for a reorder.
7. The system checks that the target chapter or lesson exists and belongs to this course (and to the given chapter for a lesson).
8. For a chapter delete, the system checks that the chapter has no lessons.
9. The system applies the change in one transaction. A new chapter or lesson is added at the end (position = max + 1). A reorder rewrites the positions to 1..n.
10. The system returns the result (201 for add, 200 for edit and reorder, 204 for delete) and the page shows the updated curriculum.
11. The instructor can go back to step 4 to do another action.

| Action | Endpoint | Success | Main rules |
|---|---|---|---|
| Add chapter | `POST /api/v1/instructor/courses/{courseId}/sections` | 201 | title required, at most 200 characters; description at most 10,000 |
| Edit chapter | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}` | 200 | only sent fields change; title cannot be blank |
| Delete chapter | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}` | 204 | only an empty chapter can be deleted |
| Reorder chapters | `PUT /api/v1/instructor/courses/{courseId}/sections/order` | 200 | body lists every chapter id of the course exactly once |
| Add lesson | `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons` | 201 | title required, at most 200 characters; description at most 10,000 |
| Edit lesson | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` | 200 | only sent fields change; title cannot be blank |
| Delete lesson | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` | 204 | removes the lesson and its material |
| Reorder lessons | `PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order` | 200 | body lists every lesson id of that chapter exactly once |

**Alternative and Exception**

- 4a. The instructor leaves the screen or declines the delete confirmation: nothing is sent and nothing is saved.
- 2a / 5a. The course does not exist: **404 COURSE_NOT_FOUND**.
- 2b / 5b. The course belongs to another instructor: **403 COURSE_FORBIDDEN**. A teaching assistant of the course may list the curriculum (step 2) but receives the same answer for every change.
- 5c. The course is not DRAFT and the request is a write: **409 COURSE_CONTENT_LOCKED**.
- 6a. The input is invalid (blank title, value too long): **400 VALIDATION_ERROR** with an `errors` map of invalid fields.
- 6b. The order list is not valid (an id is missing, repeated, or belongs to another chapter or course): **400 VALIDATION_ERROR** with `errors.ids`.
- 7a. The chapter does not exist or does not belong to this course: **404 SECTION_NOT_FOUND**.
- 7b. The lesson does not exist or does not belong to this chapter: **404 LESSON_NOT_FOUND**.
- 8a. The chapter still has lessons: **409 SECTION_NOT_EMPTY**; the instructor deletes its lessons first.
- 9a. Nothing would change (same values or same order): the system returns **200** with the unchanged curriculum. (Unverified)
- 9b. A concurrent update is detected (a database constraint or optimistic lock failure): **409 CONCURRENT_UPDATE**; the instructor reloads and tries again.
- 9c. The database save fails: rollback, no change, **500 Internal Server Error**.
- **Any step.** The user is not logged in: **401**.

**Post condition**

- **Success:**
  - The curriculum reflects the change. A reorder gives chapters positions 1 to n and lessons of a chapter positions 1 to m, with no gaps and no duplicates. Other actions keep the existing positions; deleting an item can leave a gap (positions are not renumbered after a delete).
  - A deleted chapter was empty and no longer exists; deleting a lesson also removes its material.
  - The course keeps its status (**DRAFT**, because writes are refused otherwise) and its `version`.
  - If nothing changed (9a), the curriculum is unchanged.
- **Failure:** no change is saved; the curriculum and the course status stay as before.


**Activity diagram**

```mermaid
flowchart TD
    A(["Instructor selects Edit curriculum"]) --> B{"Caller authenticated?"}
    B -- no --> X1["401 (no valid token)"]
    B -- yes --> C{"Course exists?"}
    C -- no --> X2["404 COURSE_NOT_FOUND"]
    C -- yes --> D{"Caller owns the course?"}
    D -- no --> X3["403 COURSE_FORBIDDEN"]
    D -- yes --> E["Show chapters and lessons in order (readable in any status)"]
    E --> F{"Instructor chooses an action?"}
    F -- no --> Z(["Leave the curriculum, nothing saved"])
    F -- yes --> W{"Course status is DRAFT?"}
    W -- no --> X10["409 COURSE_CONTENT_LOCKED"]
    W -- yes --> G{"Which action?"}
    G -- "add or edit" --> H{"Input valid?"}
    G -- delete --> I{"Instructor confirms?"}
    G -- reorder --> J{"Order list complete and valid?"}
    H -- no --> X4["400 VALIDATION_ERROR"]
    I -- no --> Z2(["Nothing deleted"])
    J -- no --> X5["400 VALIDATION_ERROR (errors.ids)"]
    H -- yes --> K{"Target chapter or lesson belongs to this course?"}
    I -- yes --> K
    J -- yes --> K
    K -- no --> X6["404 SECTION_NOT_FOUND or LESSON_NOT_FOUND"]
    K -- yes --> L{"Deleting a chapter that still has lessons?"}
    L -- yes --> X7["409 SECTION_NOT_EMPTY"]
    L -- no --> M{"Anything changed?"}
    M -- no --> R(["Return 200 with the unchanged curriculum"])
    M -- yes --> N["Apply change; new item goes last; a reorder renumbers positions"]
    N --> O{"Save succeeded?"}
    O -- concurrent --> X8["409 CONCURRENT_UPDATE"]
    O -- other failure --> X9["Rollback, 500 Internal Server Error"]
    O -- yes --> U(["Return 201, 200 or 204 and show the updated curriculum"])
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as PWA (React)
    participant C as InstructorContentController
    participant U as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant SR as SectionRepository
    participant LR as LessonRepository
    participant DB as PostgreSQL

    I->>P: select Edit curriculum
    P->>C: GET /api/v1/instructor/courses/{courseId}/sections
    C->>U: requireUserId(request)
    alt not logged in
        U-->>P: 401 (no valid token)
    else authenticated
        U-->>C: userId
    end
    C->>S: listSections(userId, courseId)
    S->>A: requirePermission(courseId, userId, course:content:read)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt course missing
        A-->>P: 404 COURSE_NOT_FOUND
    else caller lacks the permission (not the owner or an assistant)
        A-->>P: 403 COURSE_FORBIDDEN
    else allowed
        A-->>S: Course
        S->>SR: findByCourseIdOrderByPositionAsc(courseId)
        SR-->>S: List[Section]
        S->>LR: findForCourse(courseId)
        LR-->>S: List[Lesson]
        S-->>P: 200 chapters with lessons
    end
    P-->>I: show the curriculum

    I->>P: choose an action (delete is confirmed first)
    alt add chapter
        P->>C: POST /api/v1/instructor/courses/{courseId}/sections
        C->>S: createSection(userId, courseId, request)
    else edit chapter
        P->>C: PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}
        C->>S: updateSection(userId, courseId, sectionId, request)
    else delete chapter
        P->>C: DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}
        C->>S: deleteSection(userId, courseId, sectionId)
    else reorder chapters
        P->>C: PUT /api/v1/instructor/courses/{courseId}/sections/order
        C->>S: reorderSections(userId, courseId, request)
    else add lesson
        P->>C: POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons
        C->>S: createLesson(userId, courseId, sectionId, request)
    else edit lesson
        P->>C: PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}
        C->>S: updateLesson(userId, courseId, sectionId, lessonId, request)
    else delete lesson
        P->>C: DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}
        C->>S: deleteLesson(userId, courseId, sectionId, lessonId)
    else reorder lessons
        P->>C: PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order
        C->>S: reorderLessons(userId, courseId, sectionId, request)
    end

    S->>A: requirePermissionForUpdate(courseId, userId, course:content:update)<br/>(course row FOR UPDATE)
    A->>DB: findByIdForUpdate(courseId)
    alt course missing
        S-->>P: 404 COURSE_NOT_FOUND
    else caller is not the owner
        S-->>P: 403 COURSE_FORBIDDEN
    else course is not DRAFT
        S-->>P: 409 COURSE_CONTENT_LOCKED
    end
    alt input invalid
        S-->>P: 400 VALIDATION_ERROR
    else order list invalid
        S-->>P: 400 VALIDATION_ERROR (errors.ids)
    end
    opt action needs a section
        S->>SR: findByIdAndCourseId(sectionId, courseId)
        alt section missing
            S-->>P: 404 SECTION_NOT_FOUND
        end
    end
    opt update or delete lesson
        S->>LR: findByIdAndSectionId(lessonId, sectionId)
        alt lesson missing
            S-->>P: 404 LESSON_NOT_FOUND
        end
    end
    alt delete chapter with lessons
        S-->>P: 409 SECTION_NOT_EMPTY
    end
    S->>S: apply change (new item last, a reorder renumbers positions)
    S->>SR: save or delete sections
    S->>LR: save or delete lessons
    SR->>DB: INSERT, UPDATE or DELETE
    LR->>DB: INSERT, UPDATE or DELETE
    alt concurrent update
        S-->>P: 409 CONCURRENT_UPDATE
    else save fails
        S-->>P: rollback, 500 Internal Server Error
    else saved
        S-->>P: 201 for add, 200 for edit or reorder, 204 for delete
    end
    P-->>I: show the updated curriculum
```







---
## UC-CRS-05: Manage lesson materials

| Field | Value |
|---|---|
| ID | UC-CRS-05 |
| Name | Manage Lesson Materials |
| Primary actor | Instructor (authenticated user who owns the course, i.e. holds `course:content:update` in it) |
| Goal | Attach, replace or remove the material of a lesson: video URL, text, document or slides |
| Related FR | FR-CRS-08, FR-CRS-09 (Could), FR-CRS-10 (Should) |
| Related US | US-06 |
| Preconditions | The user is logged in (UC-ACC-02), owns the course, the course status is **DRAFT** (otherwise 409 `COURSE_CONTENT_LOCKED`), and the chapter exists (UC-CRS-04). |
| Trigger | The instructor opens a lesson and selects **Manage materials** |

**Main flow**

1. The instructor opens a lesson in the curriculum editor.
2. The system locks the course row, checks that the caller owns the course and that the course is DRAFT, and that the chapter exists; when updating or deleting, the lesson must exist too (UC-CRS-04).
3. The system shows the current material fields.
4. The instructor chooses the content type and enters the material:
   - `VIDEO`: `contentUrl` and `durationSeconds` (at least 1);
   - `TEXT`: `content`;
   - `DOCUMENT` or `SLIDES`: `contentUrl`.
5. The instructor submits:
   - a new lesson: `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons`;
   - an existing lesson: `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}`.
6. The system validates the material on the resulting values. On a patch, a null field keeps the current value and an empty string clears a nullable field; the `contentType` of an existing lesson cannot be changed. A `contentUrl`, when present for any type, must be an absolute `http` or `https` URL with a host (no user info, port at most 65535). A rejected patch leaves nothing half-applied.
7. The system saves the lesson and returns **201** for a new lesson or **200** for an update.
8. To remove the material, the instructor deletes the lesson (`DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}`); the system returns **204**. Comments written on the lesson are kept and are no longer listed.

**Content types**

| `contentType` | Required fields | Notes |
|---|---|---|
| `VIDEO` | `contentUrl`, `durationSeconds` >= 1 | Video URL and duration. |
| `TEXT` | `content` | Text body of the lesson. |
| `DOCUMENT` | `contentUrl` | Document URL. |
| `SLIDES` | `contentUrl` | Slides URL. |

**Alternative and Exception**

- 2a. The course does not exist: **404 COURSE_NOT_FOUND**.
- 2b. The course belongs to another instructor (a teaching assistant included): **403 COURSE_FORBIDDEN**.
- 2e. The course is PUBLISHED or HIDDEN: **409 COURSE_CONTENT_LOCKED**.
- 2c. The chapter does not exist or does not belong to this course: **404 SECTION_NOT_FOUND**.
- 2d. When updating or deleting, the lesson does not exist in this chapter: **404 LESSON_NOT_FOUND**.
- 4a. The instructor cancels: nothing is saved.
- 5a. The title is blank or a value is too long: **400 VALIDATION_ERROR** with an `errors` map of invalid fields.
- 5b. On create, `contentType` is missing: **400 VALIDATION_ERROR** with `errors.contentType`.
- 6e. `contentUrl` is present but is not an http or https URL: **400 VALIDATION_ERROR** with `errors.contentUrl`.
- 6a. `VIDEO` without `contentUrl`: **400 VALIDATION_ERROR** with `errors.contentUrl`.
- 6b. `VIDEO` with `durationSeconds` missing or below 1: **400 VALIDATION_ERROR** with `errors.durationSeconds`.
- 6c. `TEXT` without `content` (a blank value counts as missing): **400 VALIDATION_ERROR** with `errors.content`.
- 6d. `DOCUMENT` or `SLIDES` without `contentUrl`: **400 VALIDATION_ERROR** with `errors.contentUrl`.
- 7a. The database save fails: rollback, no change, **500 Internal Server Error**.
- 8a. The lesson delete fails: rollback, no change, **500 Internal Server Error**.
- **Any step.** The user is not logged in: **401**.
- **FR-CRS-10.** Captions and transcripts are not implemented; there is no endpoint or field for them yet.

**Post condition**

- **Success:** the lesson stores one validated material of the selected type; the lesson position and the course status are unchanged.
- **Delete:** the lesson and its material no longer exist.
- **Failure:** no material or lesson is created, changed or deleted.

**Activity diagram**

```mermaid
flowchart TD
    A(["Instructor opens a lesson and manages its material"]) --> B{"Caller authenticated?"}
    B -- no --> X1["401 (no valid token)"]
    B -- yes --> C{"Course exists?"}
    C -- no --> X2["404 COURSE_NOT_FOUND"]
    C -- yes --> D{"Caller owns the course?"}
    D -- no --> X3["403 COURSE_FORBIDDEN"]
    D -- yes --> D2{"Course status is DRAFT?"}
    D2 -- no --> X9["409 COURSE_CONTENT_LOCKED"]
    D2 -- yes --> E{"Chapter exists (and lesson exists for update/delete)?"}
    E -- no --> X4["404 SECTION_NOT_FOUND or LESSON_NOT_FOUND"]
    E -- yes --> F{"Which action?"}
    F -- "add or update" --> G["Enter the material fields for the selected content type"]
    G --> H{"Title and field lengths valid?"}
    H -- no --> X5["400 VALIDATION_ERROR"]
    H -- yes --> I{"Material valid for the content type?"}
    I -- no --> X6["400 VALIDATION_ERROR (contentType, contentUrl, content or durationSeconds)"]
    I -- yes --> J["Save the lesson"]
    J --> K{"Save succeeded?"}
    K -- no --> X7["Rollback, 500 Internal Server Error"]
    K -- yes --> L(["Return 201 for a new lesson or 200 for an update"])
    F -- remove --> M{"Instructor confirms?"}
    M -- no --> Z(["Nothing deleted"])
    M -- yes --> N["Delete the lesson and its material"]
    N --> O{"Delete succeeded?"}
    O -- no --> X8["Rollback, 500 Internal Server Error"]
    O -- yes --> P(["Return 204"])
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as PWA (React)
    participant C as InstructorContentController
    participant U as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant SR as SectionRepository
    participant LR as LessonRepository
    participant DB as PostgreSQL

    I->>P: open a lesson and choose add, update or remove material
    P->>C: POST, PATCH or DELETE .../sections/{sectionId}/lessons/{lessonId}
    C->>U: requireUserId(request)
    alt not logged in
        U-->>P: 401 (no valid token)
    else authenticated
        U-->>C: userId
    end
    C->>S: createLesson, updateLesson or deleteLesson(userId, courseId, sectionId, ...)
    S->>A: requirePermissionForUpdate(courseId, userId, course:content:update)
    A->>DB: findByIdForUpdate(courseId)
    alt course missing
        A-->>P: 404 COURSE_NOT_FOUND
    else caller is not the owner
        A-->>P: 403 COURSE_FORBIDDEN
    else course is not DRAFT
        A-->>P: 409 COURSE_CONTENT_LOCKED
    end
    S->>SR: findByIdAndCourseId(sectionId, courseId)
    alt section missing
        S-->>P: 404 SECTION_NOT_FOUND
    end
    opt update or delete
        S->>LR: findByIdAndSectionId(lessonId, sectionId)
        alt lesson missing
            S-->>P: 404 LESSON_NOT_FOUND
        end
    end
    alt add or update
        S->>S: validate title and material for contentType
        alt validation fails
            S-->>P: 400 VALIDATION_ERROR (errors map)
        end
        S->>LR: save(lesson)
        LR->>DB: INSERT or UPDATE lessons
        alt save fails
            S-->>P: rollback, 500 Internal Server Error
        else saved
            S-->>P: 201 for a new lesson or 200 for an update
        end
    else remove
        S->>LR: delete(lesson)
        LR->>DB: DELETE lessons
        alt delete fails
            S-->>P: rollback, 500 Internal Server Error
        else deleted
            S-->>P: 204
        end
    end
    P-->>I: show the updated lesson material
```

---
## UC-CRS-06: Change course visibility

| Field | Value |
|---|---|
| ID | UC-CRS-06 |
| Name | Change Course Visibility |
| Primary actor | Instructor (authenticated user who owns the course, i.e. holds `course:visibility` in it) |
| Goal | Publish, hide or restore a course so that the public catalogue reflects its visibility |
| Related FR | FR-CRS-11 |
| Related US | US-07 |
| Preconditions | The user is logged in (UC-ACC-02), the course exists and belongs to this instructor (UC-CRS-01). |
| Trigger | The instructor selects **Publish**, **Hide** or **Show again** on one of their courses |

**Main flow**

1. The instructor selects **Publish**, **Hide** or **Show again** on one of their courses.
2. The client sends `PATCH /api/v1/instructor/courses/{courseId}/visibility` with `{"visibility": "PUBLISHED", "expectedVersion": <version>}` or `{"visibility": "HIDDEN", "expectedVersion": <version>}`, where the version is the one it last loaded.
3. The system authenticates the caller, locks the course row (`FOR UPDATE`) and checks that the caller holds `course:visibility` in the course, i.e. owns it (UC-CRS-01).
4. The system validates that `visibility` and `expectedVersion` are present, compares `expectedVersion` with the stored `version`, and checks that `visibility` is `PUBLISHED` or `HIDDEN`.
4b. If an administrator hid the course (`hiddenByAdmin`) and the requested status differs from the current one, the system refuses.
5. If the requested status is the current status (`PUBLISHED` or `HIDDEN`), the system returns **200** with the unchanged course (no-op).
6. If the requested status is **HIDDEN**, the system checks that the current status is **PUBLISHED**, then sets the status to **HIDDEN**.
7. If the requested status is **PUBLISHED**, the system checks that the current status is **DRAFT** or **HIDDEN** and that the course has at least one chapter and one lesson with material. It then sets the status to **PUBLISHED** and, on the first publication, sets `publishedAt`.
8. The system saves the course in one transaction (the `version` is incremented) and returns **200** with the updated course. No event and no audit entry is written on this owner path.
9. The page shows the new status. The public catalogue (UC-CRS-01) and detail page (UC-CRS-02) include the course only while its status is **PUBLISHED**.

**Visibility transitions**

| Current status | Requested status | Result | Condition |
|---|---|---|---|
| **DRAFT** | **PUBLISHED** | **200** | At least one chapter and one lesson with material |
| **PUBLISHED** | **HIDDEN** | **200** | — |
| **HIDDEN** | **PUBLISHED** | **200** | At least one chapter and one lesson with material |
| **PUBLISHED** | **PUBLISHED** | **200** (no-op) | — |
| **HIDDEN** | **HIDDEN** | **200** (no-op) | — |
| **DRAFT** | **HIDDEN** | **409 INVALID_VISIBILITY_CHANGE** | A draft course must be published first |
| any | **DRAFT** | **409 INVALID_VISIBILITY_CHANGE** | This endpoint accepts only `PUBLISHED` and `HIDDEN` |

> Sending `DRAFT` is rejected even when the course is already **DRAFT**, because the target status is checked before the no-op check.

**Alternate and exception flows**

- 3a. The user is not logged in: **401**.
- 3b. The course does not exist: **404 COURSE_NOT_FOUND**.
- 3c. The course belongs to another instructor (a teaching assistant included): **403 COURSE_FORBIDDEN**.
- 3d. `expectedVersion` differs from the stored `version`, or the optimistic lock fails at save: **409 COURSE_VERSION_CONFLICT**; the client reloads and retries.
- 4a. `visibility` or `expectedVersion` is missing: **400 VALIDATION_ERROR** with `errors.visibility` = "Visibility is required" (or the matching field).
- 4d. An administrator hid the course and the requested status differs from the current one: **409 COURSE_HIDDEN_BY_ADMIN**; only an administrator can restore it (UC-ADM-02).
- 4b. `visibility` has an unknown value or the wrong JSON type: **400 VALIDATION_ERROR** (malformed request body).
- 4c. `visibility` is `DRAFT`: **409 INVALID_VISIBILITY_CHANGE**.
- 5a. The requested status equals the current status: **200** with the unchanged course.
- 6a. The instructor tries to hide a **DRAFT** course: **409 INVALID_VISIBILITY_CHANGE**.
- 7a. The course has no chapter or no lesson with material: **409 COURSE_NOT_READY_TO_PUBLISH**; the instructor adds the missing content (UC-CRS-04, UC-CRS-05) and tries again.
- 8a. The database save fails: the transaction is rolled back, the status is unchanged, **500 Internal Server Error**.
- **Note.** The endpoint checks the course permission `course:visibility` (held by the owner only); there is no platform role check beyond a valid token.

**Postconditions**

- **Success:** the course has the requested status. On the first publication, `publishedAt` is set; hiding the course keeps the original `publishedAt`.
- **No-op:** the course status and data are unchanged.
- **Failure:** the course keeps its previous status and data.
- **Catalogue:** a **PUBLISHED** course appears in UC-CRS-01 and UC-CRS-02; a **HIDDEN** course does not appear there, new enrolment is refused (409 `COURSE_NOT_PUBLISHED`), and already enrolled learners can still read the outline and progress but get 403 `COURSE_NOT_AVAILABLE` when opening lessons, saving a position, completing a lesson or syncing, until the course is Published again.

**Activity diagram**

```mermaid
flowchart TD
    A(["Instructor selects Publish, Hide or Show again"]) --> B{"Caller authenticated?"}
    B -- no --> X1["401 (no valid token)"]
    B -- yes --> C{"Course exists?"}
    C -- no --> X2["404 COURSE_NOT_FOUND"]
    C -- yes --> D{"Caller owns the course?"}
    D -- no --> X3["403 COURSE_FORBIDDEN"]
    D -- yes --> E{"visibility and expectedVersion present and valid?"}
    E -- no --> X4["400 VALIDATION_ERROR"]
    E -- yes --> V{"expectedVersion equals stored version?"}
    V -- no --> X10["409 COURSE_VERSION_CONFLICT"]
    V -- yes --> F{"Target is PUBLISHED or HIDDEN?"}
    F -- no --> X5["409 INVALID_VISIBILITY_CHANGE"]
    F -- yes --> HA{"Hidden by an administrator and target differs from current?"}
    HA -- yes --> X11["409 COURSE_HIDDEN_BY_ADMIN"]
    HA -- no --> G{"Current status equals target?"}
    G -- yes --> H(["Return 200 with the unchanged course"])
    G -- no --> I{"Target is HIDDEN?"}
    I -- yes --> J{"Current status is PUBLISHED?"}
    J -- no --> X6["409 INVALID_VISIBILITY_CHANGE"]
    J -- yes --> K["Set status HIDDEN"]
    K --> L["Save the course"]
    I -- no --> M{"Current status is DRAFT or HIDDEN?"}
    M -- no --> X7["409 INVALID_VISIBILITY_CHANGE"]
    M -- yes --> N{"At least one chapter and one lesson with material?"}
    N -- no --> X8["409 COURSE_NOT_READY_TO_PUBLISH"]
    N -- yes --> O["Set status PUBLISHED and publishedAt if null"]
    O --> L
    L --> P{"Save succeeded?"}
    P -- no --> X9["Rollback, 500 Internal Server Error"]
    P -- yes --> Q(["Return 200 with the updated course"])
```

**Sequence diagram**

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as PWA (React)
    participant C as InstructorCourseController
    participant U as CurrentUserProvider
    participant S as CourseService
    participant A as CourseAccess
    participant SR as SectionRepository
    participant LR as LessonRepository
    participant DB as PostgreSQL

    I->>P: select Publish, Hide or Show again
    P->>C: PATCH /api/v1/instructor/courses/{courseId}/visibility<br/>{visibility: "PUBLISHED" | "HIDDEN", expectedVersion}
    C->>C: @Valid ChangeCourseVisibilityRequest
    alt visibility is missing or malformed
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>U: requireUserId(request)
    alt not logged in
        U-->>P: 401 (no valid token)
    else authenticated
        U-->>C: userId
    end
    C->>S: changeVisibility(userId, courseId, target, expectedVersion)
    S->>A: requirePermissionForUpdate(courseId, userId, course:visibility)
    A->>DB: findByIdForUpdate(courseId)
    alt course missing
        A-->>P: 404 COURSE_NOT_FOUND
    else caller is not the owner
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course (current status, version)
    alt expectedVersion differs from the stored version
        S-->>P: 409 COURSE_VERSION_CONFLICT
    else target is null
        S-->>P: 400 VALIDATION_ERROR
    else target is not PUBLISHED or HIDDEN
        S-->>P: 409 INVALID_VISIBILITY_CHANGE
    else hidden by an administrator and target differs from current
        S-->>P: 409 COURSE_HIDDEN_BY_ADMIN
    else current status equals target
        S-->>P: 200 course (no-op)
    else target is HIDDEN
        alt current status is not PUBLISHED
            S-->>P: 409 INVALID_VISIBILITY_CHANGE
        else current status is PUBLISHED
            S->>S: set status HIDDEN
            S->>DB: save(course)
            alt save fails
                S-->>P: rollback, 500 Internal Server Error
            else saved
                DB-->>S: Course
                S-->>P: 200 course
            end
        end
    else target is PUBLISHED
        alt current status is neither DRAFT nor HIDDEN
            S-->>P: 409 INVALID_VISIBILITY_CHANGE
        else current status is DRAFT or HIDDEN
            S->>SR: countByCourseId(courseId)
            SR-->>S: chapter count
            S->>LR: countWithMaterialByCourseId(courseId)
            LR-->>S: lesson count with material
            alt no chapter or no lesson with material
                S-->>P: 409 COURSE_NOT_READY_TO_PUBLISH
            else content is ready
                S->>S: set status PUBLISHED, publishedAt if null
                S->>DB: save(course)
                alt save fails
                    S-->>P: rollback, 500 Internal Server Error
                else saved
                    DB-->>S: Course
                    S-->>P: 200 course
                end
            end
        end
    end
    P-->>I: show the new status and refresh the catalogue
```

---

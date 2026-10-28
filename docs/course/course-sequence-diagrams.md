# Course Module — Sequence Diagrams

- Base paths: `/api/v1/courses` (public) and `/api/v1/instructor/courses` (Bearer token).
- In the diagrams, `CurrentUserProvider` reads the `sub` claim of the access token (UUID) to identify the caller.
- Every instructor endpoint with `{courseId}` goes through `CourseAccess.requireOwned`:
  course not found → `404 COURSE_NOT_FOUND`; caller is not the owner → `403 COURSE_FORBIDDEN`.

## Participant conventions

| Alias | Participant | Role |
|---|---|---|
| `L` | Learner | Public actor |
| `I` | Instructor | Course owner |
| `P` | Web/PWA | API client |
| `C` | Controller | `CatalogController`, `InstructorCourseController`, `InstructorContentController` |
| `CU` | CurrentUserProvider | Resolves `userId` from the Bearer token |
| `S` | Service | `CatalogService`, `CourseService`, `CourseContentService` |
| `A` | CourseAccess | Checks existence and ownership |
| `DB` | PostgreSQL | Persistence layer (Spring Data JPA) |
| `LS` | Learning module | Calls `CourseApi` (appendix 4.1) |
| `AS` | Administration module | Calls `CourseApi` (appendix 4.2) |
| `AA` | CourseApiAdapter | Implements `CourseApi` for other modules |
| `AD` | Admin | Actor in appendix 4.2 |

## Table of contents

| # | Endpoint | Use case |
|---|---|---|
| 1.1 | `GET /api/v1/courses` | UC-CRS-01 |
| 1.2 | `GET /api/v1/courses/{slug}` | UC-CRS-02 |
| 2.1 | `GET /api/v1/instructor/courses` | UC-CRS-07 |
| 2.2 | `POST /api/v1/instructor/courses` | UC-CRS-03 |
| 2.3 | `GET /api/v1/instructor/courses/{courseId}` | UC-CRS-03 |
| 2.4 | `PATCH /api/v1/instructor/courses/{courseId}` | UC-CRS-03 |
| 2.5 | `PATCH /api/v1/instructor/courses/{courseId}/visibility` | UC-CRS-06 |
| 3.1 | `GET .../sections` | UC-CRS-04 |
| 3.2 | `POST .../sections` | UC-CRS-04 |
| 3.3 | `PATCH .../sections/{sectionId}` | UC-CRS-04 |
| 3.4 | `DELETE .../sections/{sectionId}` | UC-CRS-04 |
| 3.5 | `PUT .../sections/order` | UC-CRS-04 |
| 3.6 | `POST .../sections/{sectionId}/lessons` | UC-CRS-05 |
| 3.7 | `PATCH .../sections/{sectionId}/lessons/{lessonId}` | UC-CRS-05 |
| 3.8 | `DELETE .../sections/{sectionId}/lessons/{lessonId}` | UC-CRS-05 |
| 3.9 | `PUT .../sections/{sectionId}/lessons/order` | UC-CRS-05 |
| 4.1 | `CourseApi` — Learning reads course data (internal, no HTTP) | — |
| 4.2 | `CourseApi.changeVisibilityByAdmin` (internal, no HTTP) | — |

---

## 1. Public catalogue

### 1.1 `GET /api/v1/courses` — Browse / search catalogue (UC-CRS-01)

```mermaid
sequenceDiagram
    actor L as Learner
    participant P as Web/PWA
    participant C as CatalogController
    participant S as CatalogService
    participant DB as PostgreSQL

    L->>P: Open the catalogue, enter a keyword / filter
    P->>C: GET /api/v1/courses?keyword=&categoryId=&priceType=&sort=&page=&size=
    C->>S: search(filter, sort, page, size)
    S->>S: page = max(page, 0)<br/>size = clamp(size, 1, 50), default 20
    S->>DB: findAll(byFilter(filter, PUBLISHED), pageable)
    Note over S,DB: Only PUBLISHED courses<br/>Sort by sort + id ASC, fetch category
    DB-->>S: Page[Course]
    S->>S: map Course → CourseSummary
    S-->>C: PageResponse[CourseSummary]
    C-->>P: 200 OK (content + page)
    P-->>L: Render the list and pagination
    opt No results
        P-->>L: Show empty state
    end
```

### 1.2 `GET /api/v1/courses/{slug}` — View course details (UC-CRS-02)

```mermaid
sequenceDiagram
    actor L as Learner
    participant P as Web/PWA
    participant C as CatalogController
    participant S as CatalogService
    participant DB as PostgreSQL

    L->>P: Open the course detail page
    P->>C: GET /api/v1/courses/{slug}
    C->>S: getPublicBySlug(slug)
    S->>DB: findBySlugAndStatus(slug, PUBLISHED)
    DB-->>S: Optional[Course]
    alt Course does not exist or is not PUBLISHED
        S-->>P: 404 COURSE_NOT_FOUND
    end
    S->>DB: findByCourseIdOrderByPositionAsc(course.id)
    DB-->>S: List[Section]
    S->>DB: findForCourse(course.id)
    DB-->>S: List[Lesson] (section.position, lesson.position)
    S->>S: toDetail(): group lessons by chapter,<br/>hide contentUrl and content
    S-->>C: CourseDetail
    C-->>P: 200 OK
    P-->>L: Render course information + syllabus
```

---

## 2. Course lifecycle (Instructor)

### 2.1 `GET /api/v1/instructor/courses` — My courses (UC-CRS-07)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorCourseController
    participant CU as CurrentUserProvider
    participant S as CourseService
    participant DB as PostgreSQL

    I->>P: Open "My courses"
    P->>C: GET /api/v1/instructor/courses?q=&status=&page=&size=
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: listCourses(userId, q, status, page, size)
    S->>S: page = max(page, 0)<br/>size = clamp(size, 1, 50)
    S->>DB: findAll(byInstructor(userId, q, status), pageable)
    Note over S,DB: Sort updatedAt DESC, then id DESC
    DB-->>S: Page[Course] (with category)
    S->>S: map Course → InstructorCourseItem
    S-->>C: PageResponse[InstructorCourseItem]
    C-->>P: 200 OK
    P-->>I: Render the course list
```

### 2.2 `POST /api/v1/instructor/courses` — Create a new course (UC-CRS-03)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorCourseController
    participant CU as CurrentUserProvider
    participant S as CourseService
    participant DB as PostgreSQL

    I->>P: Enter course information and select a category
    P->>C: POST /api/v1/instructor/courses<br/>{title, description, requirements, thumbnailUrl, categoryId, price}
    C->>C: @Valid CreateCourseRequest
    alt Body violates constraints
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: createCourse(instructorId, request)
    S->>S: validate that title is not blank
    alt Title is blank
        S-->>P: 400 VALIDATION_ERROR
    end
    S->>DB: categoryRepository.findById(categoryId)
    DB-->>S: Optional[Category]
    alt Category does not exist
        S-->>P: 404 CATEGORY_NOT_FOUND
    else Category is not PUBLIC
        S-->>P: 400 VALIDATION_ERROR
    end
    S->>S: toEntity(request)<br/>instructorId = userId, status = DRAFT<br/>price = 0.00 when null
    S->>S: base = slugify(title), truncate to 180 characters
    loop Slug already exists
        S->>DB: existsBySlug(slug)
        DB-->>S: true
        S->>S: slug = base + "-" + suffix++
    end
    Note over S,DB: Loop ends when existsBySlug returns false
    S->>DB: save(course)
    Note over DB: @PrePersist sets createdAt, updatedAt
    DB-->>S: Course (id + timestamps)
    S->>S: toResponse(course)
    S-->>C: CourseResponse
    C->>C: build Location header
    C-->>P: 201 Created + Location: /api/v1/instructor/courses/{id}
    P-->>I: Open the course in the editor
```

### 2.3 `GET /api/v1/instructor/courses/{courseId}` — View the course in the editor (UC-CRS-03)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorCourseController
    participant CU as CurrentUserProvider
    participant S as CourseService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Open the course in the editor
    P->>C: GET /api/v1/instructor/courses/{courseId}
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: getCourse(userId, courseId)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>S: toResponse(course)
    S-->>C: CourseResponse
    C-->>P: 200 OK
    P-->>I: Render the edit form
```

### 2.4 `PATCH /api/v1/instructor/courses/{courseId}` — Edit course information (UC-CRS-03)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorCourseController
    participant CU as CurrentUserProvider
    participant S as CourseService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Edit course information and save
    P->>C: PATCH /api/v1/instructor/courses/{courseId}<br/>{title?, description?, requirements?, thumbnailUrl?, categoryId?, price?}
    C->>C: @Valid UpdateCourseRequest
    alt Body violates constraints
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: updateCourse(userId, courseId, request)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>S: apply patch: null field = keep current value<br/>trim title, must not be blank<br/>description/requirements/thumbnailUrl: "" → null
    alt Title is blank
        S-->>P: 400 VALIDATION_ERROR
    end
    opt categoryId is provided
        S->>DB: categoryRepository.findById(categoryId)
        DB-->>S: Optional[Category]
        alt Category does not exist
            S-->>P: 404 CATEGORY_NOT_FOUND
        else Category is not PUBLIC
            S-->>P: 400 VALIDATION_ERROR
        end
        S->>S: course.category = category
    end
    S->>DB: save(course)
    Note over DB: @PreUpdate updates updatedAt
    DB-->>S: Course
    S->>S: toResponse(course)
    S-->>C: CourseResponse
    C-->>P: 200 OK
    P-->>I: Refresh the editor UI
```

### 2.5 `PATCH /api/v1/instructor/courses/{courseId}/visibility` — Change visibility (UC-CRS-06)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorCourseController
    participant CU as CurrentUserProvider
    participant S as CourseService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Select Publish / Hide
    P->>C: PATCH /api/v1/instructor/courses/{courseId}/visibility<br/>{visibility: "PUBLISHED" | "HIDDEN"}
    C->>C: @Valid ChangeCourseVisibilityRequest
    alt visibility is missing or has the wrong type
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: changeVisibility(userId, courseId, target)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course (current status)
    alt target is null
        S-->>P: 400 VALIDATION_ERROR
    else target is not PUBLISHED / HIDDEN
        S-->>P: 409 INVALID_VISIBILITY_CHANGE
    else current == target
        S-->>P: 200 CourseResponse (no-op)
    else target == HIDDEN
        alt current is not PUBLISHED
            S-->>P: 409 INVALID_VISIBILITY_CHANGE
        else current == PUBLISHED
            S->>S: course.status = HIDDEN
            S->>DB: save(course)
            DB-->>S: Course
            S-->>P: 200 CourseResponse
        end
    else target == PUBLISHED
        alt current is neither DRAFT nor HIDDEN
            S-->>P: 409 INVALID_VISIBILITY_CHANGE
        else current is DRAFT or HIDDEN
            S->>DB: countByCourseId(courseId)
            DB-->>S: chapter count
            S->>DB: countWithMaterialByCourseId(courseId)
            DB-->>S: lesson count with material
            alt No chapter or lesson with material yet
                S-->>P: 409 COURSE_NOT_READY_TO_PUBLISH
            else Eligible to publish
                S->>S: course.status = PUBLISHED<br/>publishedAt = now() when currently null
                S->>DB: save(course)
                DB-->>S: Course
                S-->>P: 200 CourseResponse
            end
        end
    end
    P-->>I: Update the displayed status
```

---

## 3. Chapters and Lessons

### 3.1 `GET /api/v1/instructor/courses/{courseId}/sections` — List chapters (UC-CRS-04)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorContentController
    participant CU as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Open the course content tab
    P->>C: GET /api/v1/instructor/courses/{courseId}/sections
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: listSections(userId, courseId)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>DB: findByCourseIdOrderByPositionAsc(courseId)
    DB-->>S: List[Section]
    S->>DB: findForCourse(courseId)
    DB-->>S: List[Lesson] (section.position, lesson.position)
    S->>S: group lessons by section,<br/>map SectionResponse (including contentUrl/content)
    S-->>C: List[SectionResponse]
    C-->>P: 200 OK
    P-->>I: Render chapters and lessons in the editor
```

### 3.2 `POST /api/v1/instructor/courses/{courseId}/sections` — Create a chapter (UC-CRS-04)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorContentController
    participant CU as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Enter a new chapter and save
    P->>C: POST /api/v1/instructor/courses/{courseId}/sections<br/>{title, description?}
    C->>C: @Valid CreateSectionRequest
    alt Body violates constraints
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: createSection(userId, courseId, request)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>DB: findMaxPosition(courseId)
    DB-->>S: max position
    S->>S: position = max + 1<br/>trim title, description "" → null
    S->>DB: save(section)
    DB-->>S: Section
    S-->>C: SectionResponse (empty lessons)
    C->>C: build Location header
    C-->>P: 201 Created + Location: .../sections/{sectionId}
    P-->>I: Append the chapter to the end of the list
```

### 3.3 `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}` — Update a chapter (UC-CRS-04)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorContentController
    participant CU as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Edit the chapter and save
    P->>C: PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}<br/>{title?, description?}
    C->>C: @Valid UpdateSectionRequest
    alt Body violates constraints
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: updateSection(userId, courseId, sectionId, request)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>DB: findByIdAndCourseId(sectionId, courseId)
    DB-->>S: Optional[Section]
    alt Chapter not found
        S-->>P: 404 SECTION_NOT_FOUND
    end
    S->>S: apply patch: null field = keep current value<br/>trim title, must not be blank<br/>description: "" → null
    alt Title is blank
        S-->>P: 400 VALIDATION_ERROR
    end
    S->>DB: save(section)
    DB-->>S: Section
    S->>DB: findBySectionIdOrderByPositionAsc(sectionId)
    DB-->>S: List[Lesson]
    S-->>C: SectionResponse
    C-->>P: 200 OK
    P-->>I: Refresh the chapter in the editor
```

### 3.4 `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}` — Delete a chapter (UC-CRS-04)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorContentController
    participant CU as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Select delete chapter and confirm
    P->>C: DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: deleteSection(userId, courseId, sectionId)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>DB: findByIdAndCourseId(sectionId, courseId)
    DB-->>S: Optional[Section]
    alt Chapter not found
        S-->>P: 404 SECTION_NOT_FOUND
    end
    S->>DB: countBySectionId(sectionId)
    DB-->>S: lesson count
    alt Chapter still has lessons
        S-->>P: 409 SECTION_NOT_EMPTY
    else Chapter is empty
        S->>DB: delete(section)
        S-->>C: void
        C-->>P: 204 No Content
        P-->>I: Remove the chapter from the list
    end
```

### 3.5 `PUT /api/v1/instructor/courses/{courseId}/sections/order` — Reorder chapters (UC-CRS-04)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorContentController
    participant CU as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Drag and drop to reorder chapters
    P->>C: PUT /api/v1/instructor/courses/{courseId}/sections/order<br/>{ids: [uuid...]}
    C->>C: @Valid ReorderRequest
    alt ids list is missing or malformed
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: reorderSections(userId, courseId, request)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>DB: findByCourseIdOrderByPositionAsc(courseId)
    DB-->>S: current List[Section]
    S->>S: validate that ids contains every id exactly once,<br/>no missing, extra, or duplicate ids
    alt Invalid id list
        S-->>P: 400 VALIDATION_ERROR
    end
    S->>DB: UPDATE sections SET position = position + 1000000<br/>WHERE course_id = {courseId}
    Note over S,DB: Offset first so the renumbering never hits<br/>the unique (course_id, position) constraint
    S->>DB: flush()
    S->>DB: UPDATE sections SET position = 1..n in the order of ids
    S->>DB: flush()
    S->>DB: findByCourseIdOrderByPositionAsc + findForCourse
    DB-->>S: List[Section] updated + lessons
    S-->>C: List[SectionResponse]
    C-->>P: 200 OK
    P-->>I: Render the new chapter order
```

### 3.6 `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons` — Add a lesson (UC-CRS-05)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorContentController
    participant CU as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Enter a new lesson and save
    P->>C: POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons<br/>{title, description?, contentType, contentUrl?, content?, durationSeconds?}
    C->>C: @Valid CreateLessonRequest
    alt Body violates constraints
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: createLesson(userId, courseId, sectionId, request)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>DB: findByIdAndCourseId(sectionId, courseId)
    DB-->>S: Optional[Section]
    alt Chapter not found
        S-->>P: 404 SECTION_NOT_FOUND
    end
    S->>DB: findMaxPosition(sectionId)
    DB-->>S: max position
    S->>S: position = max + 1<br/>normalize description/contentUrl/content
    S->>S: validateMaterial(contentType, contentUrl, content, duration)
    alt VIDEO is missing contentUrl or duration is less than 1
        S-->>P: 400 VALIDATION_ERROR
    else TEXT is missing content
        S-->>P: 400 VALIDATION_ERROR
    else DOCUMENT / SLIDES is missing contentUrl
        S-->>P: 400 VALIDATION_ERROR
    end
    S->>DB: save(lesson)
    DB-->>S: Lesson
    S-->>C: LessonResponse
    C->>C: build Location header
    C-->>P: 201 Created + Location: .../lessons/{lessonId}
    P-->>I: Append the lesson to the end of the chapter
```

### 3.7 `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` — Update a lesson (UC-CRS-05)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorContentController
    participant CU as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Edit the lesson and save
    P->>C: PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}<br/>{title?, description?, contentType?, contentUrl?, content?, durationSeconds?}
    C->>C: @Valid UpdateLessonRequest
    alt Body violates constraints
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: updateLesson(userId, courseId, sectionId, lessonId, request)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>DB: findByIdAndCourseId(sectionId, courseId)
    DB-->>S: Optional[Section]
    alt Chapter not found
        S-->>P: 404 SECTION_NOT_FOUND
    end
    S->>DB: findByIdAndSectionId(lessonId, sectionId)
    DB-->>S: Optional[Lesson]
    alt Lesson not found
        S-->>P: 404 LESSON_NOT_FOUND
    end
    S->>S: apply patch: null field = keep current value<br/>trim title, must not be blank<br/>merge material fields with existing values
    alt Title is blank
        S-->>P: 400 VALIDATION_ERROR
    end
    S->>S: validateMaterial(type, contentUrl, content, duration)<br/>on the merged values
    alt Invalid material
        S-->>P: 400 VALIDATION_ERROR
    end
    S->>DB: save(lesson)
    DB-->>S: Lesson
    S-->>C: LessonResponse
    C-->>P: 200 OK
    P-->>I: Refresh the lesson in the editor
```

### 3.8 `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` — Delete a lesson (UC-CRS-05)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorContentController
    participant CU as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Select delete lesson and confirm
    P->>C: DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: deleteLesson(userId, courseId, sectionId, lessonId)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>DB: findByIdAndCourseId(sectionId, courseId)
    DB-->>S: Optional[Section]
    alt Chapter not found
        S-->>P: 404 SECTION_NOT_FOUND
    end
    S->>DB: findByIdAndSectionId(lessonId, sectionId)
    DB-->>S: Optional[Lesson]
    alt Lesson not found
        S-->>P: 404 LESSON_NOT_FOUND
    end
    S->>DB: delete(lesson)
    S-->>C: void
    C-->>P: 204 No Content
    P-->>I: Remove the lesson from the chapter
```

### 3.9 `PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order` — Reorder lessons (UC-CRS-05)

```mermaid
sequenceDiagram
    actor I as Instructor
    participant P as Web/PWA
    participant C as InstructorContentController
    participant CU as CurrentUserProvider
    participant S as CourseContentService
    participant A as CourseAccess
    participant DB as PostgreSQL

    I->>P: Drag and drop to reorder lessons
    P->>C: PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order<br/>{ids: [uuid...]}
    C->>C: @Valid ReorderRequest
    alt ids list is missing or malformed
        C-->>P: 400 VALIDATION_ERROR
    end
    C->>CU: requireUserId(request)
    alt Missing or invalid token
        CU-->>P: 401 Unauthorized
    end
    CU-->>C: userId
    C->>S: reorderLessons(userId, courseId, sectionId, request)
    S->>A: requireOwned(courseId, userId)
    A->>DB: findById(courseId)
    DB-->>A: Optional[Course]
    alt Course not found
        A-->>P: 404 COURSE_NOT_FOUND
    else instructorId does not match userId
        A-->>P: 403 COURSE_FORBIDDEN
    end
    A-->>S: Course
    S->>DB: findByIdAndCourseId(sectionId, courseId)
    DB-->>S: Optional[Section]
    alt Chapter not found
        S-->>P: 404 SECTION_NOT_FOUND
    end
    S->>DB: findBySectionIdOrderByPositionAsc(sectionId)
    DB-->>S: current List[Lesson]
    S->>S: validate that ids contains every id exactly once,<br/>no missing, extra, or duplicate ids
    alt Invalid id list
        S-->>P: 400 VALIDATION_ERROR
    end
    S->>DB: UPDATE lessons SET position = position + 1000000<br/>WHERE section_id = {sectionId}
    Note over S,DB: Offset first so the renumbering never hits<br/>the unique (section_id, position) constraint
    S->>DB: flush()
    S->>DB: UPDATE lessons SET position = 1..n in the order of ids
    S->>DB: flush()
    S->>S: map lessons in the order of ids
    S-->>C: List[LessonResponse]
    C-->>P: 200 OK
    P-->>I: Render the new lesson order
```

---

## 4. Appendix — Internal CourseApi (cross-module)

The `course` module also exposes the `CourseApi` interface (implemented by `CourseApiAdapter`) to the Learning and
Administration modules. Each block below is an independent call, not an HTTP request.

### 4.1 Learning reads course data

```mermaid
sequenceDiagram
    participant LS as Learning module
    participant AA as CourseApiAdapter
    participant DB as PostgreSQL

    LS->>AA: findCourse(courseId)
    AA->>DB: courses.findById(courseId)
    DB-->>AA: Optional[Course]
    AA-->>LS: Optional[CourseRef]

    LS->>AA: findCourses(courseIds)
    alt courseIds is empty
        AA-->>LS: Map.of()
    else ids provided
        AA->>DB: courses.findAllById(courseIds)
        DB-->>AA: List[Course]
        AA-->>LS: Map[UUID, CourseRef]
    end

    LS->>AA: findOrderedLessons(courseId)
    AA->>DB: lessons.findForCourse(courseId)
    DB-->>AA: List[Lesson] (chapter position, lesson position)
    AA-->>LS: List[LessonRef]

    LS->>AA: findLessons(lessonIds)
    alt lessonIds is empty
        AA-->>LS: Map.of()
    else ids provided
        AA->>DB: lessons.findAllById(lessonIds)
        DB-->>AA: List[Lesson]
        AA-->>LS: Map[UUID, LessonRef]
    end

    LS->>AA: isCourseTeamMember(courseId, userId)
    AA->>DB: courses.existsByIdAndInstructorId(courseId, userId)
    DB-->>AA: boolean
    AA-->>LS: boolean
```

### 4.2 Administration changes course visibility

```mermaid
sequenceDiagram
    actor AD as Admin
    participant AS as Administration module
    participant AA as CourseApiAdapter
    participant DB as PostgreSQL

    AD->>AS: Hide / restore a course
    AS->>AA: changeVisibilityByAdmin(courseId, newVisibility)
    AA->>DB: findById(courseId)
    DB-->>AA: Optional[Course]
    alt Course not found
        AA-->>AS: 404 COURSE_NOT_FOUND
    end
    AA->>AA: parseVisibility(newVisibility)
    alt Invalid visibility value
        AA-->>AS: 400 VALIDATION_ERROR
    end
    AA->>AA: compare current status with target
    alt current == target
        AA-->>AS: CourseRef (no-op)
    else target == HIDDEN and current is DRAFT / PUBLISHED
        AA->>DB: save(course.status = HIDDEN)
        DB-->>AA: Course
        AA-->>AS: CourseRef
    else target == PUBLISHED and current == HIDDEN
        AA->>AA: publishedAt = now() when currently null
        AA->>DB: save(course.status = PUBLISHED)
        DB-->>AA: Course
        AA-->>AS: CourseRef
    else Transition not allowed
        AA-->>AS: 409 INVALID_VISIBILITY_CHANGE
    end
```

> Note: `searchCourses(query, visibility, pageable)` uses `CourseSpecification.byFilter` and returns
> `Page<CourseRef>` for the administration screen; visibility `null` means no status filter.

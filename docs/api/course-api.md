# Course API — Course Module

Module: `course` · Base paths: `/api/v1/courses`, `/api/v1/categories`, `/api/v1/instructor/courses` · Version: 1.0

Use cases: [docs/use-cases/course-content-use-cases.md](../use-cases/course-content-use-cases.md) — browse and
search the catalogue, view a course, create/edit a course, organise content, manage materials and change
visibility.

## 1. Overview

The `course` module owns the entire lifecycle of a course: from the public catalogue where learners browse, to the
management interface instructors use to create and edit content and change the course status.

### Course status (CourseStatus)

| Status      | Meaning |
|-------------|---------|
| `DRAFT`     | Default status on creation. Visible only to the instructor; not shown in the catalogue. |
| `PUBLISHED` | Publicly visible in the catalogue. Learners can enrol. |
| `HIDDEN`    | Previously published but hidden. Enrolled learners can still access it; it does not appear in the catalogue. |

### Course level (CourseLevel)

| Level          | Meaning |
|----------------|---------|
| `BEGINNER`     | No prior knowledge required. |
| `INTERMEDIATE` | Some foundational knowledge is expected. |
| `ADVANCED`     | Deep prior knowledge and experience are expected. |

### Valid transitions

```mermaid
stateDiagram-v2
    [*] --> DRAFT: create
    DRAFT --> PUBLISHED
    PUBLISHED --> HIDDEN
    HIDDEN --> PUBLISHED
```

- Instructor: `DRAFT → PUBLISHED`, `PUBLISHED → HIDDEN`, `HIDDEN → PUBLISHED`
- Admin: `DRAFT → HIDDEN`, `PUBLISHED → HIDDEN`, `HIDDEN → PUBLISHED`
- Publish condition: the course must have at least 1 chapter and 1 lesson with material.

### Permissions

| Endpoint group | Requirement |
|---|---|
| `GET /api/v1/courses/**` | Public, no token required |
| `GET /api/v1/instructor/courses/**` | Bearer token |
| `POST/PATCH/PUT/DELETE /api/v1/instructor/courses/**` | Bearer token + course owner |

## 2. Conventions

- Content-type: `application/json; charset=utf-8`.
- Timestamps: ISO-8601 local datetime (for example `2026-09-30T08:15:00`).
- **Patch semantics** (for `PATCH`): `null` means "keep the current value"; an empty string `""` on a nullable
  field clears the value (`null` in the database).
- Pagination: default `page=0`, `size=20`, maximum `size=50`.
- Errors follow RFC 9457 Problem Details plus a `code` field:

```json
{
  "type": "about:blank",
  "title": "Conflict",
  "status": 409,
  "detail": "A DRAFT course cannot be changed to HIDDEN",
  "instance": "/api/v1/instructor/courses/abc/visibility",
  "code": "INVALID_VISIBILITY_CHANGE"
}
```

### Error codes

| HTTP | `code` | When |
|------|--------|------|
| 400  | `VALIDATION_ERROR` | Invalid body (missing required field, wrong data type, etc.). |
| 401  | *(empty body)* | Missing or invalid/expired access token. |
| 403  | `COURSE_FORBIDDEN` | Valid token, but the caller is not the course owner. |
| 404  | `COURSE_NOT_FOUND` | Course not found by id or slug. |
| 404  | `SECTION_NOT_FOUND` | Chapter not found. |
| 404  | `LESSON_NOT_FOUND` | Lesson not found. |
| 404  | `CATEGORY_NOT_FOUND` | Category does not exist. |
| 409  | `INVALID_VISIBILITY_CHANGE` | Transition not allowed. |
| 409  | `COURSE_NOT_READY_TO_PUBLISH` | No chapter or lesson with material yet. |
| 409  | `SECTION_NOT_EMPTY` | Cannot delete a chapter that still has lessons. |

## 3. Endpoint summary

### 3.1 CatalogController — `/api/v1/courses` (Public)

| # | Method | Path | Auth | Use case | Description |
|---|--------|------|------|----------|-------------|
| 1 | GET | `/api/v1/courses` | Public | UC-CRS-01 | Browse / search the catalogue |
| 2 | GET | `/api/v1/courses/{slug}` | Public | UC-CRS-02 | View course details |

### 3.2 InstructorCourseController — `/api/v1/instructor/courses` (Bearer)

| # | Method | Path | Auth | Use case | Description |
|---|--------|------|------|----------|-------------|
| 3 | GET | `/api/v1/instructor/courses` | Bearer | UC-CRS-07 | List the instructor's courses |
| 4 | POST | `/api/v1/instructor/courses` | Bearer | UC-CRS-03 | Create a new course (Draft) |
| 5 | GET | `/api/v1/instructor/courses/{courseId}` | Bearer + owner | UC-CRS-03 | View a course in the editor |
| 6 | PATCH | `/api/v1/instructor/courses/{courseId}` | Bearer + owner | UC-CRS-03 | Edit course information |
| 7 | PATCH | `/api/v1/instructor/courses/{courseId}/visibility` | Bearer + owner | UC-CRS-06 | Change course status |

### 3.3 InstructorContentController — `/api/v1/instructor/courses/{courseId}/sections` (Bearer)

| # | Method | Path | Auth | Use case | Description |
|---|--------|------|------|----------|-------------|
| 8  | GET    | `.../sections` | Bearer + owner | UC-CRS-04 | List chapters (including lessons per chapter) |
| 9  | POST   | `.../sections` | Bearer + owner | UC-CRS-04 | Create a new chapter |
| 10 | PATCH  | `.../sections/{sectionId}` | Bearer + owner | UC-CRS-04 | Update a chapter |
| 11 | DELETE | `.../sections/{sectionId}` | Bearer + owner | UC-CRS-04 | Delete a chapter (must be empty) |
| 12 | PUT    | `.../sections/order` | Bearer + owner | UC-CRS-04 | Reorder chapters |
| 13 | POST   | `.../sections/{sectionId}/lessons` | Bearer + owner | UC-CRS-05 | Add a lesson to a chapter |
| 14 | PATCH  | `.../sections/{sectionId}/lessons/{lessonId}` | Bearer + owner | UC-CRS-05 | Update a lesson |
| 15 | DELETE | `.../sections/{sectionId}/lessons/{lessonId}` | Bearer + owner | UC-CRS-05 | Delete a lesson |
| 16 | PUT    | `.../sections/{sectionId}/lessons/order` | Bearer + owner | UC-CRS-05 | Reorder lessons |

### 3.4 CategoryController — `/api/v1/categories` (Public)

| # | Method | Path | Auth | Use case | Description |
|---|--------|------|------|----------|-------------|
| 17 | GET | `/api/v1/categories` | Public | UC-CRS-01 | List categories for the catalogue filter |

## 4. Endpoint details

---

### 4.1 `GET /api/v1/courses` — Browse the catalogue

**UC-CRS-01** · Public · Returns only courses with status `PUBLISHED`.

**Query parameters:**

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `keyword` | string | no | — | Search by title or description (case-insensitive). |
| `categoryId` | UUID | no | — | Filter by category. Use an `id` returned by `GET /api/v1/categories`. |
| `level` | enum | no | — | Filter by `BEGINNER`, `INTERMEDIATE` or `ADVANCED`. |
| `sort` | enum | no | `NEWEST` | `NEWEST` or `LATEST`. |
| `page` | int | no | `0` | Page (0-based). |
| `size` | int | no | `20` | Page size, maximum 50. |

**Response `200 OK`:**

```json
{
  "content": [
    {
      "id": "a1b2c3d4-...",
      "slug": "java-programming",
      "title": "Java Programming",
      "thumbnailUrl": "https://example.com/thumb.jpg",
      "categoryName": "Programming",
      "level": "INTERMEDIATE"
    }
  ],
  "page": {
    "size": 20,
    "number": 0,
    "totalElements": 42,
    "totalPages": 3
  }
}
```

---

### 4.2 `GET /api/v1/courses/{slug}` — View course details

**UC-CRS-02** · Public · Returns only a course with status `PUBLISHED`. Material URLs (`contentUrl`) and contents are not returned,
to protect the content.

**Path parameter:** `slug` — the course's unique slug.

**Response `200 OK`:**

```json
{
  "id": "a1b2c3d4-...",
  "slug": "java-programming",
  "title": "Java Programming",
  "thumbnailUrl": "https://example.com/thumb.jpg",
  "description": "Java course from beginner to advanced...",
  "requirements": "Basic programming knowledge.",
  "categorySlug": "programming",
  "categoryName": "Programming",
  "level": "INTERMEDIATE",
  "status": "PUBLISHED",
  "instructorId": "uuid-...",
  "publishedAt": "2026-09-01T10:00:00",
  "updatedAt": "2026-10-01T08:30:00",
  "sections": [
    {
      "id": "uuid-section-1",
      "title": "Chapter 1: Introduction",
      "description": null,
      "position": 1,
      "lessons": [
        {
          "id": "uuid-lesson-1",
          "title": "Installing the JDK",
          "description": null,
          "contentType": "VIDEO",
          "durationSeconds": 600,
          "position": 1
        }
      ]
    }
  ]
}
```

**Errors:** `404 COURSE_NOT_FOUND`.

---

### 4.3 `GET /api/v1/instructor/courses` — List the instructor's courses

**UC-CRS-07** · Bearer · Returns all courses belonging to the signed-in instructor, sorted by the newest
`updatedAt`.

**Query parameters:**

| Parameter | Type | Required | Default | Description |
|-----------|------|----------|---------|-------------|
| `q` | string | no | — | Search by title or description. |
| `status` | enum | no | — | Filter by `DRAFT`, `PUBLISHED`, or `HIDDEN`. |
| `page` | int | no | `0` | Page (0-based). |
| `size` | int | no | `20` | Page size, maximum 50. |

**Response `200 OK`:**

```json
{
  "content": [
    {
      "id": "a1b2c3d4-...",
      "title": "Java Programming",
      "slug": "java-programming",
      "thumbnailUrl": null,
      "level": "INTERMEDIATE",
      "status": "PUBLISHED",
      "categoryName": "Programming",
      "createdAt": "2026-08-01T09:00:00",
      "updatedAt": "2026-10-01T08:30:00",
      "publishedAt": "2026-09-01T10:00:00"
    }
  ],
  "page": {
    "size": 20,
    "number": 0,
    "totalElements": 5,
    "totalPages": 1
  }
}
```

---

### 4.4 `POST /api/v1/instructor/courses` — Create a new course

**UC-CRS-03 / FR-CRS-05** · Bearer · A new course always starts in `DRAFT` status. The slug is generated
automatically from the title.

**Request body:**

```json
{
  "title": "Java Programming",
  "subtitle": "From zero to backend developer",
  "description": "Java course from beginner to advanced.",
  "requirements": "Basic programming knowledge.",
  "thumbnailUrl": "https://example.com/thumb.jpg",
  "categoryId": "d4e5f6a7-b8c9-4d0e-8f1a-2b3c4d5e6f70",
  "level": "INTERMEDIATE"
}
```

| Field | Type | Required | Constraint |
|-------|------|----------|------------|
| `title` | string | **yes** | 1–200 characters. |
| `subtitle` | string | no | Maximum 200 characters. |
| `description` | string | no | Maximum 10000 characters. |
| `requirements` | string | no | Maximum 5000 characters. |
| `thumbnailUrl` | string | no | Maximum 500 characters. |
| `categoryId` | UUID | **yes** | Must be the id of a PUBLIC category from `GET /api/v1/categories`. |
| `level` | enum | **yes** | `BEGINNER`, `INTERMEDIATE` or `ADVANCED`. |

**Response `201 Created`** + header `Location: /api/v1/instructor/courses/{id}`:

```json
{
  "id": "a1b2c3d4-...",
  "title": "Java Programming",
  "subtitle": "From zero to backend developer",
  "slug": "java-programming",
  "description": "Java course from beginner to advanced.",
  "requirements": "Basic programming knowledge.",
  "thumbnailUrl": "https://example.com/thumb.jpg",
  "level": "INTERMEDIATE",
  "status": "DRAFT",
  "categoryId": "d4e5f6a7-b8c9-4d0e-8f1a-2b3c4d5e6f70",
  "categoryTitle": "Programming",
  "instructorId": "uuid-...",
  "createdAt": "2026-10-28T10:00:00",
  "updatedAt": "2026-10-28T10:00:00",
  "publishedAt": null
}
```

**Errors:** `400 VALIDATION_ERROR`, `404 CATEGORY_NOT_FOUND`.

---

### 4.5 `GET /api/v1/instructor/courses/{courseId}` — View a course in the editor

**UC-CRS-03** · Bearer + owner.

**Path parameter:** `courseId` — the course UUID.

**Response `200 OK`:** same structure as `CourseResponse` in section 4.4.

**Errors:** `403 COURSE_FORBIDDEN`, `404 COURSE_NOT_FOUND`.

---

### 4.6 `PATCH /api/v1/instructor/courses/{courseId}` — Edit course information

**UC-CRS-03 / FR-CRS-06** · Bearer + owner · Patch semantics: a `null` field in the body keeps the current value.

**Request body:** (all fields are optional)

```json
{
  "title": "New name",
  "subtitle": "New subtitle",
  "description": "New description",
  "requirements": "",
  "thumbnailUrl": null,
  "categoryId": "e5f6a7b8-c9d0-4e1f-8a2b-3c4d5e6f7a80",
  "level": "INTERMEDIATE"
}
```

| Field | Type | Constraint |
|-------|------|------------|
| `title` | string | Maximum 200 characters; must not be blank if provided. |
| `subtitle` | string | Maximum 200 characters; `""` → clear. |
| `description` | string | Maximum 10000 characters; `""` → clear. |
| `requirements` | string | Maximum 5000 characters; `""` → clear. |
| `thumbnailUrl` | string | Maximum 500 characters; `""` → clear. |
| `categoryId` | UUID | Must be the id of a PUBLIC category if provided. |
| `level` | enum | `BEGINNER`, `INTERMEDIATE` or `ADVANCED`; omission keeps the current value. |

**Response `200 OK`:** same structure as `CourseResponse`.

**Errors:** `400 VALIDATION_ERROR`, `403 COURSE_FORBIDDEN`, `404 COURSE_NOT_FOUND`, `404 CATEGORY_NOT_FOUND`.

---

### 4.7 `PATCH /api/v1/instructor/courses/{courseId}/visibility` — Change course status

**UC-CRS-06 / FR-CRS-11** · Bearer + owner.

**Valid transitions (instructor):**

| From | To | Additional condition |
|------|----|----------------------|
| `DRAFT` | `PUBLISHED` | Must have ≥ 1 chapter and ≥ 1 lesson with material. |
| `PUBLISHED` | `HIDDEN` | — |
| `HIDDEN` | `PUBLISHED` | Must have ≥ 1 chapter and ≥ 1 lesson with material. |

**Request body:**

```json
{ "visibility": "PUBLISHED" }
```

| Field | Type | Required | Valid values |
|-------|------|----------|--------------|
| `visibility` | enum | **yes** | `PUBLISHED` or `HIDDEN`. |

**Response `200 OK`:** same structure as `CourseResponse`, with the updated status.

**Errors:** `400 VALIDATION_ERROR`, `403 COURSE_FORBIDDEN`, `404 COURSE_NOT_FOUND`, `409 INVALID_VISIBILITY_CHANGE`,
`409 COURSE_NOT_READY_TO_PUBLISH`.

> **Note:** Sending the current status is a no-op: it returns `200` without changing anything.

---

### 4.8 `GET /api/v1/instructor/courses/{courseId}/sections` — List chapters

**UC-CRS-04** · Bearer + owner.

**Response `200 OK`:**

```json
[
  {
    "id": "uuid-section-1",
    "title": "Chapter 1: Introduction",
    "description": "Course overview.",
    "position": 1,
    "lessons": [
      {
        "id": "uuid-lesson-1",
        "title": "Installing the JDK",
        "description": null,
        "contentType": "VIDEO",
        "contentUrl": "https://cdn.example.com/videos/1.mp4",
        "content": null,
        "durationSeconds": 600,
        "position": 1
      }
    ]
  }
]
```

> Unlike the public API (`CourseDetail`), this endpoint returns both `contentUrl` and `content` of the lesson.

**Errors:** `403 COURSE_FORBIDDEN`, `404 COURSE_NOT_FOUND`.

---

### 4.9 `POST /api/v1/instructor/courses/{courseId}/sections` — Create a new chapter

**UC-CRS-04** · Bearer + owner · A new chapter is appended at the end (position = max + 1).

**Request body:**

```json
{
  "title": "Chapter 2: Java Syntax",
  "description": "Variables, data types, loops."
}
```

| Field | Type | Required | Constraint |
|-------|------|----------|------------|
| `title` | string | **yes** | 1–200 characters. |
| `description` | string | no | Maximum 10000 characters. |

**Response `201 Created`** + header `Location: .../sections/{sectionId}`:

```json
{
  "id": "uuid-section-2",
  "title": "Chapter 2: Java Syntax",
  "description": "Variables, data types, loops.",
  "position": 2,
  "lessons": []
}
```

**Errors:** `400 VALIDATION_ERROR`, `403 COURSE_FORBIDDEN`, `404 COURSE_NOT_FOUND`.

---

### 4.10 `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}` — Update a chapter

**UC-CRS-04** · Bearer + owner · Patch semantics.

**Request body:** (all fields are optional)

```json
{
  "title": "New chapter name",
  "description": ""
}
```

**Response `200 OK`:** `SectionResponse` including the lesson list.

**Errors:** `400 VALIDATION_ERROR`, `403 COURSE_FORBIDDEN`, `404 SECTION_NOT_FOUND`.

---

### 4.11 `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}` — Delete a chapter

**UC-CRS-04** · Bearer + owner · The chapter must not contain any lessons.

**Response `204 No Content`.**

**Errors:** `403 COURSE_FORBIDDEN`, `404 SECTION_NOT_FOUND`, `409 SECTION_NOT_EMPTY`.

---

### 4.12 `PUT /api/v1/instructor/courses/{courseId}/sections/order` — Reorder chapters

**UC-CRS-04 / FR-CRS-07** · Bearer + owner · The `ids` list must contain exactly every existing chapter id,
no missing and no extra ids.

**Request body:**

```json
{ "ids": ["uuid-section-2", "uuid-section-1", "uuid-section-3"] }
```

| Field | Type | Required | Constraint |
|-------|------|----------|------------|
| `ids` | UUID[] | **yes** | Must contain every chapter id of the course exactly once. |

**Response `200 OK`:** list of `SectionResponse` in the new order.

**Errors:** `400 VALIDATION_ERROR`, `403 COURSE_FORBIDDEN`, `404 COURSE_NOT_FOUND`.

---

### 4.13 `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons` — Add a lesson

**UC-CRS-05** · Bearer + owner · A new lesson is appended at the end of the chapter (position = max + 1).

**Material rules by ContentType:**

| `contentType` | `contentUrl` | `content` | `durationSeconds` |
|---------------|-------------|-----------|-------------------|
| `VIDEO` | required | — | required (≥ 1) |
| `TEXT` | — | required | — |
| `DOCUMENT` | required | — | — |
| `SLIDES` | required | — | — |

**Request body:**

```json
{
  "title": "Installing the JDK",
  "description": null,
  "contentType": "VIDEO",
  "contentUrl": "https://cdn.example.com/videos/1.mp4",
  "content": null,
  "durationSeconds": 600
}
```

| Field | Type | Required | Constraint |
|-------|------|----------|------------|
| `title` | string | **yes** | 1–200 characters. |
| `description` | string | no | Maximum 10000 characters. |
| `contentType` | enum | **yes** | `VIDEO`, `TEXT`, `DOCUMENT`, `SLIDES`. |
| `contentUrl` | string | depends on type | Maximum 500 characters. |
| `content` | string | depends on type | Maximum 100000 characters. |
| `durationSeconds` | int | depends on type | ≥ 1. |

**Response `201 Created`** + header `Location: .../lessons/{lessonId}`:

```json
{
  "id": "uuid-lesson-1",
  "title": "Installing the JDK",
  "description": null,
  "contentType": "VIDEO",
  "contentUrl": "https://cdn.example.com/videos/1.mp4",
  "content": null,
  "durationSeconds": 600,
  "position": 1
}
```

**Errors:** `400 VALIDATION_ERROR`, `403 COURSE_FORBIDDEN`, `404 SECTION_NOT_FOUND`.

---

### 4.14 `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` — Update a lesson

**UC-CRS-05** · Bearer + owner · Patch semantics; material validation is performed on the combined value
(new value + existing value).

**Request body:** (all fields are optional)

```json
{
  "title": "New name",
  "durationSeconds": 720
}
```

**Response `200 OK`:** `LessonResponse`.

**Errors:** `400 VALIDATION_ERROR`, `403 COURSE_FORBIDDEN`, `404 SECTION_NOT_FOUND`, `404 LESSON_NOT_FOUND`.

---

### 4.15 `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` — Delete a lesson

**UC-CRS-05** · Bearer + owner.

**Response `204 No Content`.**

**Errors:** `403 COURSE_FORBIDDEN`, `404 SECTION_NOT_FOUND`, `404 LESSON_NOT_FOUND`.

---

### 4.16 `PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order` — Reorder lessons

**UC-CRS-05 / FR-CRS-07** · Bearer + owner · The `ids` list must contain exactly every lesson id of the chapter.

**Request body:**

```json
{ "ids": ["uuid-lesson-3", "uuid-lesson-1", "uuid-lesson-2"] }
```

**Response `200 OK`:** list of `LessonResponse` in the new order.

**Errors:** `400 VALIDATION_ERROR`, `403 COURSE_FORBIDDEN`, `404 SECTION_NOT_FOUND`.

---

### 4.17 `GET /api/v1/categories` — List categories for the catalogue filter

**UC-CRS-01** · Public · Returns every category with status `PUBLIC`, sorted by title, so the client can build
the category filter. The response is a plain JSON array, not a paged response. `id` is the UUID to pass as
`categoryId` to `GET /api/v1/courses`; no authentication is required.

**Response `200 OK`:**

```json
[
  {
    "id": "a1b2c3d4-...",
    "title": "Programming",
    "slug": "programming"
  }
]
```

## 5. Reference data types

### ContentType

| Value | Description |
|-------|-------------|
| `VIDEO` | Video lesson; requires `contentUrl` and `durationSeconds`. |
| `TEXT` | Text lesson; requires `content`. |
| `DOCUMENT` | Document (PDF, Word, etc.); requires `contentUrl`. |
| `SLIDES` | Lecture slides; requires `contentUrl`. |

### CourseSort (catalogue)

| Value | Sort order |
|-------|------------|
| `NEWEST` (default) | `publishedAt` descending |
| `LATEST` | `publishedAt` ascending |

### CourseLevel

| Value | Description |
|-------|-------------|
| `BEGINNER` | No prior knowledge required. |
| `INTERMEDIATE` | Some foundational knowledge is expected. |
| `ADVANCED` | Deep prior knowledge and experience are expected. |

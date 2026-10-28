# Course and Content Module – API Documentation

| Item | Value |
|---|---|
| Project | LearnAnywhere – Online Learning Platform (CO3103, Group 13) |
| Module | Course and Content (`com.project.online_platform.course`) |
| API version | v1 |
| Base path | `/api/v1` |
| Source use cases | UC-CRS-03A Create Course, UC-CRS-03B Edit Course Information, UC-CRS-04 Organise Chapters and Lessons, UC-CRS-05 Manage Lesson Materials |
| Last updated | 2026-10-28 |

**Endpoint status legend**

- **Team list**: the path is in the team's agreed API list.
- **Placeholder**: the path is not in the team's list yet and must be confirmed (`GET /categories` and the four `/materials` endpoints).

> "Chapter" in the UI and the use cases is called **Section** in the API and the data model.

---

## 1. Conventions

### 1.1 Authentication and authorization

| Item | Rule |
|---|---|
| Scheme | `Authorization: Bearer <JWT>` |
| Instructor endpoints | The caller must be logged in and have the role `INSTRUCTOR` |
| Ownership | The course must belong to the caller (`course.instructorId` equals the id in the token). Otherwise `403 COURSE_NOT_OWNED` |
| Public endpoint | `GET /api/v1/categories` needs no token |

### 1.2 Content types

| Case | Header |
|---|---|
| JSON request and response | `Content-Type: application/json` |
| File upload (`POST .../materials`) | `Content-Type: multipart/form-data` |
| Responses | `application/json`, except `204 No Content` (no body) |

### 1.3 Data types

| Type | Format |
|---|---|
| Ids (`courseId`, `sectionId`, `lessonId`, `materialId`, `categoryId`, `instructorId`) | `Long`, positive integer. A malformed path id returns `400 VALIDATION_FAILED` |
| Price | decimal, at most 10 integer digits and 2 decimal digits, not negative |
| Timestamps | ISO 8601 in UTC, for example `2026-10-28T08:30:00Z` |
| `position` | integer starting at 1, continuous, no gaps and no duplicates |

### 1.4 Standard error response

Every error uses the same structure.

```json
{
  "status": 400,
  "code": "VALIDATION_FAILED",
  "message": "Input data is invalid.",
  "errors": [
    { "field": "title", "message": "must not be blank" }
  ],
  "timestamp": "2026-10-28T08:30:00Z",
  "path": "/api/v1/instructor/courses"
}
```

| Field | Type | Description |
|---|---|---|
| `status` | integer | HTTP status code |
| `code` | string | Stable error code used by the frontend (see section 5) |
| `message` | string | Human-readable message |
| `errors` | array, optional | Field-level details. Used by `VALIDATION_FAILED`, `FIELD_LOCKED` and `INVALID_ORDER` |
| `timestamp` | string | Time of the error |
| `path` | string | Request path |

An unexpected server error that has no specific code returns `500 INTERNAL_ERROR` in the same structure (recommended, not defined in the use cases).

### 1.5 Order of checks

The server checks a request in this order and returns the first failure:

1. Authentication (`401 UNAUTHORIZED`)
2. Role (`403 INSTRUCTOR_ONLY`)
3. The course exists (`404 COURSE_NOT_FOUND`)
4. The caller owns the course (`403 COURSE_NOT_OWNED`)
5. The course status allows the request (`409 COURSE_LOCKED_PENDING`)
6. Input validation (`400`)
7. Target objects exist (`404`)
8. Business rules (`409`)
9. "Nothing changed" shortcut (`200`, no save)
10. Save (`409` concurrency, `500` failure)

`POST /instructor/courses` has no course yet, so it starts with validation and then checks the category.

---

## 2. Business rules and state transitions

### 2.1 Course status

| Status | Meaning |
|---|---|
| `DRAFT` | Being created or edited, not submitted |
| `PENDING_APPROVAL` | Submitted, waiting for the administrator |
| `REJECTED` | Rejected by the administrator |
| `PUBLIC` | Approved and visible in the catalogue |
| `HIDDEN` | Not visible in the catalogue |

### 2.2 What each status allows

| Status | Edit course information | Locked fields | Change curriculum or materials | Status after a successful change |
|---|---|---|---|---|
| `DRAFT` | Yes | none | Yes | `DRAFT` |
| `PENDING_APPROVAL` | No (`409 COURSE_LOCKED_PENDING`) | all | No (`409 COURSE_LOCKED_PENDING`), but curriculum and material lists can be read | not applicable |
| `REJECTED` | Yes | none | Yes | **becomes `DRAFT`** |
| `PUBLIC` | Yes | `title`, `categoryId`, `price` | Yes | stays `PUBLIC`, **no re-approval** |
| `HIDDEN` | Yes | `title`, `categoryId`, `price` | Yes | stays `HIDDEN` |

A request that changes nothing returns `200` with the current data, saves nothing and does **not** change the status.

### 2.3 Rules

| Code | Rule |
|---|---|
| BR-CRS-02 | The slug is generated once, from the title, when the course is created. It is unique. If it already exists the system appends `-2`, `-3`, and so on. If the unique constraint rejects a save because two requests collided, the system generates a new suffix and retries once. |
| BR-CRS-03 | The course status decides whether a request is allowed (table 2.2). |
| BR-CRS-04 | Course input validation (see the field tables). |
| BR-CRS-0E | Chapter: `title` required, at most 200 characters; `description` at most 2,000. Lesson: `title` required, at most 200; `description` at most 5,000. |
| BR-CRS-0F | Positions are continuous from 1. A new chapter or lesson goes last. After a delete or a reorder, positions are renumbered. A reorder list must contain every id exactly once. |
| BR-CRS-0G | A `PUBLIC` course must keep at least one lesson. |
| BR-CRS-0H | A `PENDING_APPROVAL` course cannot be changed. A successful change turns a `REJECTED` course into `DRAFT`. A `PUBLIC` course is not sent for approval again. |
| BR-CRS-0I | Allowed files: MP4 video, PDF, PPT, PPTX. MP4 at most 500 MB, other files at most 50 MB. |

> BR-CRS-0E to 0I are temporary codes. Replace them with the team's real numbers.

---

## 3. Endpoint overview

| ID | Use case | Method and path | Success | Role | Status |
|---|---|---|---|---|---|
| C1 | UC-CRS-03A, 03B | `GET /api/v1/categories` | 200 | public | Placeholder |
| CR1 | UC-CRS-03A | `POST /api/v1/instructor/courses` | 201 | INSTRUCTOR | Team list |
| CR2 | UC-CRS-03B | `GET /api/v1/instructor/courses/{courseId}` | 200 | INSTRUCTOR (owner) | Team list |
| CR3 | UC-CRS-03B | `PATCH /api/v1/instructor/courses/{courseId}` | 200 | INSTRUCTOR (owner) | Team list |
| CU1 | UC-CRS-04 | `GET /api/v1/instructor/courses/{courseId}/sections` | 200 | INSTRUCTOR (owner) | Team list |
| CU2 | UC-CRS-04 | `POST /api/v1/instructor/courses/{courseId}/sections` | 201 | INSTRUCTOR (owner) | Team list |
| CU3 | UC-CRS-04 | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}` | 200 | INSTRUCTOR (owner) | Team list |
| CU4 | UC-CRS-04 | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}` | 204 | INSTRUCTOR (owner) | Team list |
| CU5 | UC-CRS-04 | `PUT /api/v1/instructor/courses/{courseId}/sections/order` | 200 | INSTRUCTOR (owner) | Team list |
| CU6 | UC-CRS-04 | `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons` | 201 | INSTRUCTOR (owner) | Team list |
| CU7 | UC-CRS-04 | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` | 200 | INSTRUCTOR (owner) | Team list |
| CU8 | UC-CRS-04 | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` | 204 | INSTRUCTOR (owner) | Team list |
| CU9 | UC-CRS-04 | `PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order` | 200 | INSTRUCTOR (owner) | Team list |
| M1 | UC-CRS-05 | `GET .../lessons/{lessonId}/materials` | 200 | INSTRUCTOR (owner) | Placeholder |
| M2 | UC-CRS-05 | `POST .../lessons/{lessonId}/materials` | 201 | INSTRUCTOR (owner) | Placeholder |
| M3 | UC-CRS-05 | `PATCH .../lessons/{lessonId}/materials/{materialId}` | 200 | INSTRUCTOR (owner) | Placeholder |
| M4 | UC-CRS-05 | `DELETE .../lessons/{lessonId}/materials/{materialId}` | 204 | INSTRUCTOR (owner) | Placeholder |

In the material endpoints, `...` stands for `/api/v1/instructor/courses/{courseId}/sections/{sectionId}`.

---

## 4. Endpoint details

### 4.0 Shared objects

**Course object**

| Field | Type | Description |
|---|---|---|
| `id` | long | Course id |
| `title` | string | Title |
| `slug` | string | Unique slug, never changed after creation |
| `description` | string or null | Description |
| `requirements` | string or null | Requirements |
| `thumbnailUrl` | string or null | Thumbnail URL |
| `price` | decimal | Price, `0.00` means free |
| `status` | string | `DRAFT`, `PENDING_APPROVAL`, `REJECTED`, `PUBLIC`, `HIDDEN` |
| `category` | object | `{ "id": long, "name": string }` |
| `instructorId` | long | Owner |
| `createdAt`, `updatedAt` | string | Timestamps |

```json
{
  "id": 12,
  "title": "Java Spring Boot for Beginners",
  "slug": "java-spring-boot-for-beginners",
  "description": "Build a REST API step by step.",
  "requirements": "Basic Java knowledge.",
  "thumbnailUrl": "https://example.com/thumbs/spring-boot.png",
  "price": 150000.00,
  "status": "DRAFT",
  "category": { "id": 3, "name": "Backend Development" },
  "instructorId": 7,
  "createdAt": "2026-10-28T08:30:00Z",
  "updatedAt": "2026-10-28T08:30:00Z"
}
```

**Section object**: `{ "id", "title", "description", "position", "lessons": [Lesson] }`

**Lesson object**: `{ "id", "title", "description", "position" }`

**Material object**

| Field | Type | Description |
|---|---|---|
| `id` | long | Material id |
| `title` | string | Display title |
| `type` | string | `VIDEO`, `PDF` or `SLIDES` |
| `originalFileName` | string | Name of the uploaded file |
| `contentType` | string | MIME type |
| `sizeBytes` | long | File size |
| `position` | integer | Position in the lesson |
| `createdAt` | string | Upload time |

The storage key is internal and is never returned.

---

### 4.1 Category

#### C1. List PUBLIC categories

| Item | Value |
|---|---|
| Summary | Returns the categories with status PUBLIC. The instructor uses them in the create and edit course forms. |
| Method and path | `GET /api/v1/categories` |
| Status | **Placeholder** |
| Security | No authentication |
| Path and query parameters | none |
| Request headers | none |
| Request body | none |

**Success: 200 OK**

```json
{
  "items": [
    { "id": 3, "name": "Backend Development", "slug": "backend-development" },
    { "id": 4, "name": "Artificial Intelligence", "slug": "artificial-intelligence" }
  ]
}
```

**Errors**: none defined. An unexpected failure returns `500 INTERNAL_ERROR`.

**Notes**: only categories with status PUBLIC are returned. The list can be empty. The create form then cannot be submitted.

---

### 4.2 Course management

#### CR1. Create course (UC-CRS-03A)

| Item | Value |
|---|---|
| Summary | An instructor creates a new course in `DRAFT` status. |
| Method and path | `POST /api/v1/instructor/courses` |
| Security | Bearer JWT, role `INSTRUCTOR` |
| Path and query parameters | none |
| Request headers | `Authorization`, `Content-Type: application/json` |

**Request body**

| Field | Type | Required | Constraints | Description |
|---|---|---|---|---|
| `title` | string | yes | not blank, at most 200 characters | Course title |
| `description` | string | no | at most 10,000 characters | Description |
| `requirements` | string | no | at most 5,000 characters | Requirements |
| `thumbnailUrl` | string | no | at most 500 characters | Thumbnail URL |
| `categoryId` | long | yes | the category must exist and be PUBLIC | Category |
| `price` | decimal | no | not negative, at most 10 integer digits and 2 decimal digits. **Empty or missing means 0** | Price |

```json
{
  "title": "Java Spring Boot for Beginners",
  "description": "Build a REST API step by step.",
  "requirements": "Basic Java knowledge.",
  "thumbnailUrl": "https://example.com/thumbs/spring-boot.png",
  "categoryId": 3,
  "price": 150000
}
```

**Success: 201 Created**

Header: `Location: /api/v1/instructor/courses/12`. Body: Course object (see 4.0) with `status = DRAFT`.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Missing title or category, a value is too long, price is negative or malformed. `errors` lists the fields |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 404 | `CATEGORY_NOT_FOUND` | No category with `categoryId` |
| 409 | `CATEGORY_NOT_AVAILABLE` | The category exists but is not PUBLIC |
| 500 | `COURSE_CREATE_FAILED` | The save failed. Everything is rolled back and no course is created |

**Notes**

- `status` is set to `DRAFT` and `instructorId` is taken from the token. Both are ignored if sent in the body.
- The slug is generated from the title (BR-CRS-02). A duplicate gets a suffix `-2`, `-3`, and so on.
- The course does not appear in the public catalogue until it is approved.

---

#### CR2. Get course for editing (UC-CRS-03B)

| Item | Value |
|---|---|
| Summary | Loads one of the instructor's courses to fill the edit form. |
| Method and path | `GET /api/v1/instructor/courses/{courseId}` |
| Security | Bearer JWT, role `INSTRUCTOR`, the caller owns the course |
| Request headers | `Authorization` |

**Path parameters**

| Name | Type | Required | Description |
|---|---|---|---|
| `courseId` | long | yes | Course id |

**Success: 200 OK**

Body: Course object plus the derived field `lockedFields`, the fields shown read-only in the edit form for the current status.

```json
{
  "id": 12,
  "title": "Java Spring Boot for Beginners",
  "slug": "java-spring-boot-for-beginners",
  "description": "Build a REST API step by step.",
  "requirements": "Basic Java knowledge.",
  "thumbnailUrl": "https://example.com/thumbs/spring-boot.png",
  "price": 150000.00,
  "status": "PUBLIC",
  "category": { "id": 3, "name": "Backend Development" },
  "instructorId": 7,
  "createdAt": "2026-10-28T08:30:00Z",
  "updatedAt": "2026-10-29T10:00:00Z",
  "lockedFields": ["title", "categoryId", "price"]
}
```

`lockedFields` is empty for `DRAFT` and `REJECTED`, and contains `title`, `categoryId`, `price` for `PUBLIC` and `HIDDEN`.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | `courseId` is not a valid number |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 409 | `COURSE_LOCKED_PENDING` | The course status is `PENDING_APPROVAL` |

---

#### CR3. Update course information (UC-CRS-03B)

| Item | Value |
|---|---|
| Summary | Partially updates the information of a course. Only the fields that are sent change. |
| Method and path | `PATCH /api/v1/instructor/courses/{courseId}` |
| Security | Bearer JWT, role `INSTRUCTOR`, the caller owns the course |
| Request headers | `Authorization`, `Content-Type: application/json` |

**Path parameters**

| Name | Type | Required | Description |
|---|---|---|---|
| `courseId` | long | yes | Course id |

**Request body** (every field is optional)

| Field | Type | Constraints | Description |
|---|---|---|---|
| `title` | string | not blank, at most 200 characters. Locked on `PUBLIC` and `HIDDEN` | Title |
| `description` | string or null | at most 10,000 characters. `null` clears it | Description |
| `requirements` | string or null | at most 5,000 characters. `null` clears it | Requirements |
| `thumbnailUrl` | string or null | at most 500 characters. `null` clears it | Thumbnail URL |
| `categoryId` | long | must exist and be PUBLIC. Locked on `PUBLIC` and `HIDDEN` | Category |
| `price` | decimal or null | not negative, at most 10 integer digits and 2 decimal digits. **`null` or empty sets the price to 0; leaving the field out keeps the current price.** Locked on `PUBLIC` and `HIDDEN` | Price |

```json
{
  "description": "Build and deploy a REST API step by step.",
  "thumbnailUrl": "https://example.com/thumbs/new.png"
}
```

**Success: 200 OK**

Body: the updated Course object. If nothing changed, the body is the current course and nothing is saved.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | A sent field is invalid (blank title, value too long, negative or malformed price, bad id) |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `CATEGORY_NOT_FOUND` | The new category does not exist |
| 409 | `CATEGORY_NOT_AVAILABLE` | The new category exists but is not PUBLIC. Skipped if the category is unchanged, even when the current category is no longer PUBLIC |
| 409 | `COURSE_LOCKED_PENDING` | The course status is `PENDING_APPROVAL` |
| 409 | `FIELD_LOCKED` | The course is `PUBLIC` or `HIDDEN` and `title`, `categoryId` or `price` is sent with a different value. `errors` lists the field names |
| 409 | `COURSE_MODIFIED_CONCURRENTLY` | Another update was saved first (optimistic locking). The client reloads and edits again |
| 500 | `COURSE_UPDATE_FAILED` | The save failed. Rolled back, nothing changed |

Example of `FIELD_LOCKED`:

```json
{
  "status": 409,
  "code": "FIELD_LOCKED",
  "message": "These fields cannot be changed while the course is PUBLIC or HIDDEN.",
  "errors": [
    { "field": "title", "message": "locked" },
    { "field": "price", "message": "locked" }
  ],
  "timestamp": "2026-10-29T10:05:00Z",
  "path": "/api/v1/instructor/courses/12"
}
```

**Notes**

- The slug never changes, even when the title changes (BR-CRS-02).
- Sending a locked field with the **same** value as the current one is not a change and does not cause `FIELD_LOCKED`.
- If the course was `REJECTED`, a successful change makes it `DRAFT`. A `PUBLIC` or `HIDDEN` course keeps its status and is not sent for approval again.
- If no sent field differs from the current value, the response is `200` and the course, including `updatedAt`, is unchanged.

---

### 4.3 Curriculum management (UC-CRS-04)

All curriculum write endpoints share these rules:

- Security: Bearer JWT, role `INSTRUCTOR`, the caller owns the course.
- A `PENDING_APPROVAL` course cannot be changed (`409 COURSE_LOCKED_PENDING`).
- A successful change turns a `REJECTED` course into `DRAFT`. `PUBLIC` and `HIDDEN` courses keep their status.
- Every write runs in one transaction. A concurrent update returns `409 CURRICULUM_MODIFIED_CONCURRENTLY` and a failed save returns `500 CURRICULUM_UPDATE_FAILED`, both with no change.
- A request that changes nothing returns `200` and saves nothing.

#### CU1. Get curriculum

| Item | Value |
|---|---|
| Summary | Returns all chapters of the course with their lessons, in order. |
| Method and path | `GET /api/v1/instructor/courses/{courseId}/sections` |
| Security | Bearer JWT, role `INSTRUCTOR`, the caller owns the course |
| Path parameters | `courseId` (long, required) |

**Success: 200 OK**

`readOnly` is derived. It is `true` when the course status is `PENDING_APPROVAL`.

```json
{
  "courseId": 12,
  "courseStatus": "DRAFT",
  "readOnly": false,
  "sections": [
    {
      "id": 1,
      "title": "Getting started",
      "description": "Set up the tools.",
      "position": 1,
      "lessons": [
        { "id": 10, "title": "Install the JDK", "description": null, "position": 1 },
        { "id": 11, "title": "Create the project", "description": null, "position": 2 }
      ]
    },
    {
      "id": 2,
      "title": "REST controllers",
      "description": null,
      "position": 2,
      "lessons": []
    }
  ]
}
```

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | `courseId` is not a valid number |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |

A `PENDING_APPROVAL` course can be read here (read-only).

---

#### CU2. Add chapter

| Item | Value |
|---|---|
| Summary | Adds a chapter at the end of the course. |
| Method and path | `POST /api/v1/instructor/courses/{courseId}/sections` |
| Path parameters | `courseId` (long, required) |
| Request headers | `Authorization`, `Content-Type: application/json` |

**Request body**

| Field | Type | Required | Constraints |
|---|---|---|---|
| `title` | string | yes | not blank, at most 200 characters |
| `description` | string | no | at most 2,000 characters |

```json
{ "title": "REST controllers", "description": "Build the first endpoints." }
```

**Success: 201 Created**

Header: `Location: /api/v1/instructor/courses/12/sections/2`. Body: Section object with an empty `lessons` array and `position` equal to the number of chapters.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Blank title or value too long |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Another change was saved first |
| 500 | `CURRICULUM_UPDATE_FAILED` | The save failed, rolled back |

---

#### CU3. Edit chapter

| Item | Value |
|---|---|
| Summary | Partially updates a chapter. |
| Method and path | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}` |
| Path parameters | `courseId` (long, required), `sectionId` (long, required) |
| Request headers | `Authorization`, `Content-Type: application/json` |

**Request body** (every field is optional)

| Field | Type | Constraints |
|---|---|---|
| `title` | string | not blank, at most 200 characters |
| `description` | string or null | at most 2,000 characters, `null` clears it |

```json
{ "title": "Building REST controllers" }
```

**Success: 200 OK**: the updated Section object. If nothing changed, the current Section object is returned and nothing is saved.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Blank title or value too long |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `SECTION_NOT_FOUND` | The chapter does not exist or is not in this course |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Another change was saved first |
| 500 | `CURRICULUM_UPDATE_FAILED` | The save failed, rolled back |

---

#### CU4. Delete chapter

| Item | Value |
|---|---|
| Summary | Deletes a chapter together with its lessons and materials. |
| Method and path | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}` |
| Path parameters | `courseId` (long, required), `sectionId` (long, required) |
| Request headers | `Authorization` |
| Request body | none |

**Success: 204 No Content** (no body)

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | A path id is not a valid number |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `SECTION_NOT_FOUND` | The chapter does not exist or is not in this course |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 409 | `COURSE_MUST_KEEP_LESSON` | The course is `PUBLIC` and the delete would leave it without any lesson |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Another change was saved first |
| 500 | `CURRICULUM_UPDATE_FAILED` | The save failed, rolled back |

**Notes**: the lessons and materials of the chapter are deleted (cascade). Their files are removed from Object Storage. If a file cannot be removed, it is marked for later cleanup and the request still succeeds. Positions of the remaining chapters are renumbered. The client sends the request only after the instructor confirms.

---

#### CU5. Reorder chapters

| Item | Value |
|---|---|
| Summary | Sets the order of all chapters of a course. |
| Method and path | `PUT /api/v1/instructor/courses/{courseId}/sections/order` |
| Path parameters | `courseId` (long, required) |
| Request headers | `Authorization`, `Content-Type: application/json` |

**Request body**

| Field | Type | Required | Constraints |
|---|---|---|---|
| `sectionIds` | array of long | yes | Must contain every chapter id of the course exactly once: no missing, no extra, no duplicate |

The array order is the new order. Positions become 1 to n.

```json
{ "sectionIds": [2, 1, 3] }
```

**Success: 200 OK**: the full curriculum, same body as CU1, in the new order. If the order is the same as the current one, nothing is saved.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `INVALID_ORDER` | An id is missing, repeated, or does not belong to this course. `errors` can list the offending ids |
| 400 | `VALIDATION_FAILED` | `sectionIds` is missing or not an array of numbers |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Another change was saved first |
| 500 | `CURRICULUM_UPDATE_FAILED` | The save failed, rolled back |

---

#### CU6. Add lesson

| Item | Value |
|---|---|
| Summary | Adds a lesson at the end of a chapter. |
| Method and path | `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons` |
| Path parameters | `courseId` (long, required), `sectionId` (long, required) |
| Request headers | `Authorization`, `Content-Type: application/json` |

**Request body**

| Field | Type | Required | Constraints |
|---|---|---|---|
| `title` | string | yes | not blank, at most 200 characters |
| `description` | string | no | at most 5,000 characters |

```json
{ "title": "Create the project", "description": "Use Spring Initializr." }
```

**Success: 201 Created**

Header: `Location: /api/v1/instructor/courses/12/sections/1/lessons/11`. Body: Lesson object.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Blank title or value too long |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `SECTION_NOT_FOUND` | The chapter does not exist or is not in this course |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Another change was saved first |
| 500 | `CURRICULUM_UPDATE_FAILED` | The save failed, rolled back |

---

#### CU7. Edit lesson

| Item | Value |
|---|---|
| Summary | Partially updates a lesson. |
| Method and path | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` |
| Path parameters | `courseId`, `sectionId`, `lessonId` (all long, required) |
| Request headers | `Authorization`, `Content-Type: application/json` |

**Request body** (every field is optional)

| Field | Type | Constraints |
|---|---|---|
| `title` | string | not blank, at most 200 characters |
| `description` | string or null | at most 5,000 characters, `null` clears it |

```json
{ "title": "Create the Spring Boot project" }
```

**Success: 200 OK**: the updated Lesson object. If nothing changed, the current Lesson object is returned and nothing is saved.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Blank title or value too long |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `SECTION_NOT_FOUND` | The chapter does not exist or is not in this course |
| 404 | `LESSON_NOT_FOUND` | The lesson does not exist or is not in this chapter |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Another change was saved first |
| 500 | `CURRICULUM_UPDATE_FAILED` | The save failed, rolled back |

---

#### CU8. Delete lesson

| Item | Value |
|---|---|
| Summary | Deletes a lesson together with its materials. |
| Method and path | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}` |
| Path parameters | `courseId`, `sectionId`, `lessonId` (all long, required) |
| Request headers | `Authorization` |
| Request body | none |

**Success: 204 No Content** (no body)

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | A path id is not a valid number |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `SECTION_NOT_FOUND` | The chapter does not exist or is not in this course |
| 404 | `LESSON_NOT_FOUND` | The lesson does not exist or is not in this chapter |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 409 | `COURSE_MUST_KEEP_LESSON` | The course is `PUBLIC` and this is its last lesson |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Another change was saved first |
| 500 | `CURRICULUM_UPDATE_FAILED` | The save failed, rolled back |

**Notes**: the materials of the lesson are deleted and their files removed from Object Storage (best effort, with cleanup marking). Positions of the remaining lessons in the chapter are renumbered.

---

#### CU9. Reorder lessons

| Item | Value |
|---|---|
| Summary | Sets the order of all lessons of one chapter. |
| Method and path | `PUT /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/order` |
| Path parameters | `courseId`, `sectionId` (long, required) |
| Request headers | `Authorization`, `Content-Type: application/json` |

**Request body**

| Field | Type | Required | Constraints |
|---|---|---|---|
| `lessonIds` | array of long | yes | Must contain every lesson id of that chapter exactly once: no missing, no extra, no duplicate |

```json
{ "lessonIds": [11, 10, 12] }
```

**Success: 200 OK**: the Section object with its lessons in the new order. If the order is the same as the current one, nothing is saved.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `INVALID_ORDER` | An id is missing, repeated, or belongs to another chapter or course |
| 400 | `VALIDATION_FAILED` | `lessonIds` is missing or not an array of numbers |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `SECTION_NOT_FOUND` | The chapter does not exist or is not in this course |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Another change was saved first |
| 500 | `CURRICULUM_UPDATE_FAILED` | The save failed, rolled back |

Moving a lesson to another chapter is not supported by this API.

---

### 4.4 Lesson materials (UC-CRS-05)

> **Placeholder.** The four endpoints below are not in the team's API list yet. Confirm the paths with the team.

Shared rules:

- Security: Bearer JWT, role `INSTRUCTOR`, the caller owns the course.
- In the material endpoints, a chapter that does not exist in the course, or a lesson that does not exist in the chapter, returns `404 LESSON_NOT_FOUND`.
- Add, rename and delete are not allowed when the course is `PENDING_APPROVAL` (`409 COURSE_LOCKED_PENDING`). Listing is allowed.
- A successful add, rename or delete turns a `REJECTED` course into `DRAFT`. `PUBLIC` and `HIDDEN` courses keep their status.

#### M1. List materials of a lesson

| Item | Value |
|---|---|
| Summary | Returns the materials attached to a lesson. |
| Method and path | `GET /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials` |
| Path parameters | `courseId`, `sectionId`, `lessonId` (all long, required) |
| Request headers | `Authorization` |

**Success: 200 OK**

```json
{
  "lessonId": 10,
  "materials": [
    {
      "id": 100,
      "title": "Lecture video",
      "type": "VIDEO",
      "originalFileName": "lecture-01.mp4",
      "contentType": "video/mp4",
      "sizeBytes": 73400320,
      "position": 1,
      "createdAt": "2026-10-28T09:00:00Z"
    },
    {
      "id": 101,
      "title": "Slides",
      "type": "SLIDES",
      "originalFileName": "lecture-01.pptx",
      "contentType": "application/vnd.openxmlformats-officedocument.presentationml.presentation",
      "sizeBytes": 2097152,
      "position": 2,
      "createdAt": "2026-10-28T09:05:00Z"
    }
  ]
}
```

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | A path id is not a valid number |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `LESSON_NOT_FOUND` | The lesson does not exist in this chapter and course |

---

#### M2. Upload a material

| Item | Value |
|---|---|
| Summary | Uploads a file, stores it in Object Storage and attaches it to the lesson. |
| Method and path | `POST /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials` |
| Path parameters | `courseId`, `sectionId`, `lessonId` (all long, required) |
| Request headers | `Authorization`, `Content-Type: multipart/form-data` |

**Request body (form fields)**

| Field | Type | Required | Constraints |
|---|---|---|---|
| `file` | binary | yes | MP4 video (`video/mp4`) at most 500 MB; PDF (`application/pdf`), PPT (`application/vnd.ms-powerpoint`) or PPTX (`application/vnd.openxmlformats-officedocument.presentationml.presentation`) at most 50 MB |
| `title` | string | no | at most 200 characters. Defaults to the file name |

Example (curl):

```bash
curl -X POST "https://host/api/v1/instructor/courses/12/sections/1/lessons/10/materials" \
  -H "Authorization: Bearer <JWT>" \
  -F "file=@lecture-01.mp4;type=video/mp4" \
  -F "title=Lecture video"
```

**Success: 201 Created**

Header: `Location: .../materials/100`. Body: Material object, with `position` at the end of the lesson.

```json
{
  "id": 100,
  "title": "Lecture video",
  "type": "VIDEO",
  "originalFileName": "lecture-01.mp4",
  "contentType": "video/mp4",
  "sizeBytes": 73400320,
  "position": 1,
  "createdAt": "2026-10-28T09:00:00Z"
}
```

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `FILE_REQUIRED` | No file was sent |
| 400 | `VALIDATION_FAILED` | The title is too long |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `LESSON_NOT_FOUND` | The lesson does not exist in this chapter and course |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 413 | `FILE_TOO_LARGE` | The file is larger than the limit for its type |
| 415 | `UNSUPPORTED_FILE_TYPE` | The file type is not MP4, PDF, PPT or PPTX |
| 500 | `MATERIAL_SAVE_FAILED` | The database save failed after the upload. The uploaded file is removed and no material is created |
| 503 | `STORAGE_UNAVAILABLE` | Object Storage is not available. Nothing is saved and the instructor can try again later |

**Notes**

- The file is uploaded first, then the record is saved. If the save fails, the server deletes the uploaded file (compensation), so no file is left behind.
- The type is checked from the file extension and the content type. The server should not rely on the extension alone.
- The framework upload limit (for example `spring.servlet.multipart.max-file-size`) must be at least 500 MB. A request rejected by the framework must also return `413 FILE_TOO_LARGE` in the standard error format.

---

#### M3. Rename a material

| Item | Value |
|---|---|
| Summary | Changes the title of a material. The file is not changed. |
| Method and path | `PATCH /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials/{materialId}` |
| Path parameters | `courseId`, `sectionId`, `lessonId`, `materialId` (all long, required) |
| Request headers | `Authorization`, `Content-Type: application/json` |

**Request body**

| Field | Type | Required | Constraints |
|---|---|---|---|
| `title` | string | yes | not blank, at most 200 characters |

```json
{ "title": "Lecture 1 – Introduction" }
```

**Success: 200 OK**: the updated Material object.

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | The title is blank or too long |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `LESSON_NOT_FOUND` | The lesson does not exist in this chapter and course |
| 404 | `MATERIAL_NOT_FOUND` | The material does not exist in this lesson |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |

---

#### M4. Delete a material

| Item | Value |
|---|---|
| Summary | Deletes a material and its file. |
| Method and path | `DELETE /api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials/{materialId}` |
| Path parameters | `courseId`, `sectionId`, `lessonId`, `materialId` (all long, required) |
| Request headers | `Authorization` |
| Request body | none |

**Success: 204 No Content** (no body)

**Errors**

| Status | Code | When |
|---|---|---|
| 400 | `VALIDATION_FAILED` | A path id is not a valid number |
| 401 | `UNAUTHORIZED` | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor |
| 404 | `COURSE_NOT_FOUND` | The course does not exist |
| 404 | `LESSON_NOT_FOUND` | The lesson does not exist in this chapter and course |
| 404 | `MATERIAL_NOT_FOUND` | The material does not exist in this lesson |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` |
| 500 | `MATERIAL_DELETE_FAILED` | The database delete failed. Rolled back and the material stays |

**Notes**: the record is deleted first, then the file is removed from Object Storage. If the file cannot be removed, the response is still `204` and the file is marked for later cleanup. To replace a file, delete the material and upload a new one.

---

## 5. Error code index

| HTTP | Code | Meaning | Endpoints |
|---|---|---|---|
| 400 | `VALIDATION_FAILED` | Invalid input or malformed path id | CR1, CR2, CR3, CU1 to CU4, CU5 to CU9, M1 to M4 |
| 400 | `INVALID_ORDER` | The order list is incomplete, has duplicates or foreign ids | CU5, CU9 |
| 400 | `FILE_REQUIRED` | No file in the upload | M2 |
| 401 | `UNAUTHORIZED` | Not logged in | all except C1 |
| 403 | `INSTRUCTOR_ONLY` | The user is not an Instructor | all except C1 |
| 403 | `COURSE_NOT_OWNED` | The course belongs to another instructor | CR2, CR3, CU1 to CU9, M1 to M4 |
| 404 | `COURSE_NOT_FOUND` | The course does not exist | CR2, CR3, CU1 to CU9, M1 to M4 |
| 404 | `CATEGORY_NOT_FOUND` | The category does not exist | CR1, CR3 |
| 404 | `SECTION_NOT_FOUND` | The chapter does not exist in this course | CU3, CU4, CU6 to CU9 |
| 404 | `LESSON_NOT_FOUND` | The lesson (or its chapter, for materials) does not exist | CU7, CU8, M1 to M4 |
| 404 | `MATERIAL_NOT_FOUND` | The material does not exist in this lesson | M3, M4 |
| 409 | `CATEGORY_NOT_AVAILABLE` | The category is not PUBLIC | CR1, CR3 |
| 409 | `COURSE_LOCKED_PENDING` | The course is `PENDING_APPROVAL` | CR2, CR3, CU2 to CU9, M2 to M4 |
| 409 | `FIELD_LOCKED` | A locked field was changed on a `PUBLIC` or `HIDDEN` course | CR3 |
| 409 | `COURSE_MUST_KEEP_LESSON` | The delete would leave a `PUBLIC` course without lessons | CU4, CU8 |
| 409 | `COURSE_MODIFIED_CONCURRENTLY` | Concurrent update of the course | CR3 |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Concurrent update of the curriculum | CU2 to CU9 |
| 413 | `FILE_TOO_LARGE` | The file is larger than the limit | M2 |
| 415 | `UNSUPPORTED_FILE_TYPE` | The file type is not allowed | M2 |
| 500 | `COURSE_CREATE_FAILED` | The course could not be saved | CR1 |
| 500 | `COURSE_UPDATE_FAILED` | The course update could not be saved | CR3 |
| 500 | `CURRICULUM_UPDATE_FAILED` | The curriculum change could not be saved | CU2 to CU9 |
| 500 | `MATERIAL_SAVE_FAILED` | The material record could not be saved | M2 |
| 500 | `MATERIAL_DELETE_FAILED` | The material could not be deleted | M4 |
| 500 | `INTERNAL_ERROR` | Unexpected error (recommended, not in the use cases) | all |
| 503 | `STORAGE_UNAVAILABLE` | Object Storage is not available | M2 |

---

## 6. Assumptions and open items

1. `GET /api/v1/categories` and the four `/materials` endpoints are **placeholders**. They are not in the team's API list.
2. `GET .../sections` returns each chapter with its lessons nested, because the team list has no `GET lessons` endpoint.
3. `CR2` returns `409 COURSE_LOCKED_PENDING` for a `PENDING_APPROVAL` course, as written in UC-CRS-03B. `CU1` and `M1` still allow reading such a course. `lockedFields` (CR2) and `readOnly` (CU1) are derived fields added for the frontend.
4. In `CR3`, an empty or `null` price means 0 (flow 5b of UC-CRS-03B), while a missing price field keeps the current price.
5. File limits and allowed types (BR-CRS-0I), field lengths for chapters and lessons (BR-CRS-0E) and the `COURSE_MUST_KEEP_LESSON` rule (BR-CRS-0G) are design decisions. Adjust them if the team decides otherwise.
6. Concurrency (`*_MODIFIED_CONCURRENTLY`) is detected on the server with optimistic locking when the save is made. The client does not send a version.
7. Deleting a chapter or lesson of a `PUBLIC` course may affect learner progress. This must be agreed with the Learning module (cascade or keep the history).
8. The submit, review and visibility endpoints (`PATCH .../visibility` and the administrator endpoints) are not covered here. Add them when their use cases are written.
9. Category creation will be a separate use case. This document only lists PUBLIC categories.

# API — Course and content (UC-CRS-03, UC-CRS-04, UC-CRS-05)

Scope: create and edit course (UC-CRS-03A, 03B), organise chapters and lessons (UC-CRS-04), manage lesson materials (UC-CRS-05).
Status changes (publish, hide, show) belong to UC-CRS-06 and are not part of this file.

## 1. Conventions

| Item | Rule |
|---|---|
| Base path | `/api/v1` |
| Format | JSON, UTF-8. Add material uses `multipart/form-data` |
| Auth | Every endpoint needs a logged-in user with the Instructor role |
| Dates | ISO-8601 UTC |

Error body (align with the project's error format):

```json
{
  "code": "VALIDATION_FAILED",
  "message": "Input is invalid",
  "details": [ { "field": "title", "message": "must not be blank" } ]
}
```

`details` is filled for `VALIDATION_FAILED` and `FIELD_LOCKED`.

### Course lifecycle

```java
public enum CourseStatus { DRAFT, PUBLISHED, HIDDEN }
```

```mermaid
stateDiagram-v2
    [*] --> DRAFT: create (UC-CRS-03A)
    DRAFT --> PUBLISHED: instructor publishes (UC-CRS-06)
    PUBLISHED --> HIDDEN: instructor hides (UC-CRS-06)
    HIDDEN --> PUBLISHED: instructor shows again (UC-CRS-06)
```

There is no admin approval. The instructor alone decides when a course is visible. Only `PUBLISHED` courses appear in the public catalogue.

| Status | Edit course (UC-03B) | Curriculum (UC-04) | Materials (UC-05) |
|---|---|---|---|
| DRAFT | All fields | Read and change | Read and change |
| PUBLISHED | `title`, `category`, `price` locked | Read and change; a delete cannot remove the last lesson | Read and change |
| HIDDEN | `title`, `category`, `price` locked | Read and change | Read and change |

The endpoints in this file never change the course status.

### Common checks (CC)

Every endpoint starts with these, in this order.

| Check | Error |
|---|---|
| Not logged in | `401` |
| Logged in but not an Instructor | `403 INSTRUCTOR_ONLY` |
| Course does not exist | `404 COURSE_NOT_FOUND` |
| Course belongs to another instructor | `403 COURSE_NOT_OWNED` |

### Course object

```json
{
  "id": 12,
  "title": "Java Spring Boot from zero",
  "slug": "java-spring-boot-from-zero",
  "description": "…",
  "requirements": "…",
  "thumbnailUrl": "https://cdn.example.com/t/12.jpg",
  "price": 499000.00,
  "status": "DRAFT",
  "category": { "id": 3, "title": "Programming" },
  "instructorId": 7,
  "publishedAt": null,
  "createdAt": "2026-10-28T08:30:00Z",
  "updatedAt": "2026-10-28T08:30:00Z"
}
```

---

## 2. UC-CRS-03: Create and edit course

### 2.1 UC-CRS-03A — Create course

`POST /api/v1/instructor/courses`

The form needs the list of PUBLIC categories: `GET /api/v1/categories` (see the category API). `PUBLIC` here is the status of a category, not of a course.

**Request body**

| Field | Type | Required | Rule (BR-CRS-04) |
|---|---|---|---|
| `title` | string | Yes | At most 200 characters |
| `description` | string | No | At most 10,000 characters |
| `requirements` | string | No | At most 5,000 characters |
| `thumbnailUrl` | string | No | At most 500 characters |
| `categoryId` | number | Yes | Category must exist and have status PUBLIC |
| `price` | decimal | No | Not negative, at most 10 integer and 2 decimal digits. Empty means 0 (free) |

```json
{
  "title": "Java Spring Boot from zero",
  "description": "…",
  "requirements": "…",
  "thumbnailUrl": "https://cdn.example.com/t/12.jpg",
  "categoryId": 3,
  "price": 499000
}
```

**Processing**

1. Common checks (CC).
2. Validate the input (BR-CRS-04).
3. Check the category exists and is PUBLIC.
4. Build the course: category, `instructorId` from the logged-in account, status `DRAFT`, price (0 if empty).
5. Generate a unique slug from the title (BR-CRS-02). If the slug exists, append `-2`, `-3`, … until it is unique.
6. Save in one transaction. If the unique constraint rejects the slug (two courses at the same time), generate a new suffix and retry once.

**Success: 201** — course object with `status: "DRAFT"`. The course is not in the public catalogue until the instructor publishes it (UC-CRS-06).

**Errors**

| Status | Code | When |
|---|---|---|
| 401 | — | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | Not an Instructor |
| 400 | `VALIDATION_FAILED` | Missing title or category, value too long, negative or malformed price. `details` lists the invalid fields |
| 404 | `CATEGORY_NOT_FOUND` | Category does not exist |
| 409 | `CATEGORY_NOT_AVAILABLE` | Category exists but is not PUBLIC |
| 500 | `COURSE_CREATE_FAILED` | Save failed, rolled back, no course created |

### 2.2 UC-CRS-03B — Load a course for editing (steps 1–3)

`GET /api/v1/instructor/courses/{courseId}`

Used by the edit form. The page reads `status` to show `title`, `category` and `price` read-only when the status is `PUBLISHED` or `HIDDEN`.

**Success: 200** — course object.

**Errors**

| Status | Code | When |
|---|---|---|
| 401 | — | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | Not an Instructor |
| 404 | `COURSE_NOT_FOUND` | Course does not exist |
| 403 | `COURSE_NOT_OWNED` | Course belongs to another instructor |

### 2.3 UC-CRS-03B — Edit course

`PATCH /api/v1/instructor/courses/{courseId}`

Only the fields that are sent change. Same validation as 2.1. The slug never changes, even if the title changes.

**Request body** (all fields optional)

| Field | Type | Rule |
|---|---|---|
| `title` | string | At most 200 characters. Locked on PUBLISHED and HIDDEN |
| `description` | string | At most 10,000 characters |
| `requirements` | string | At most 5,000 characters |
| `thumbnailUrl` | string | At most 500 characters |
| `categoryId` | number | Must exist and be PUBLIC. Locked on PUBLISHED and HIDDEN |
| `price` | decimal | Not negative, at most 10 integer and 2 decimal digits. Sent empty means 0. Locked on PUBLISHED and HIDDEN |

```json
{ "description": "New description", "thumbnailUrl": "https://cdn.example.com/t/12b.jpg" }
```

**Processing (in this order)**

1. Common checks (CC).
2. Validate the input (BR-CRS-04). An empty price becomes 0.
3. If `categoryId` changed: the new category exists and is PUBLIC. If it is unchanged, this check is skipped, even if the current category is no longer PUBLIC.
4. If the course is PUBLISHED or HIDDEN: `title`, `categoryId` and `price` must not change.
5. If nothing changed: save nothing.
6. Apply the changes, set the update time, save in one transaction (optimistic locking).

**Success: 200** — the updated course object. If nothing changed, 200 with the unchanged course and the same `updatedAt`. The status is not changed. A PUBLISHED course stays visible in the catalogue.

**Errors**

| Status | Code | When |
|---|---|---|
| 401 | — | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | Not an Instructor |
| 404 | `COURSE_NOT_FOUND` | Course does not exist |
| 403 | `COURSE_NOT_OWNED` | Course belongs to another instructor |
| 400 | `VALIDATION_FAILED` | Invalid input. `details` lists the invalid fields |
| 404 | `CATEGORY_NOT_FOUND` | New category does not exist |
| 409 | `CATEGORY_NOT_AVAILABLE` | New category is not PUBLIC |
| 409 | `FIELD_LOCKED` | PUBLISHED or HIDDEN course and the request changes `title`, `categoryId` or `price`. `details` lists the field names |
| 409 | `COURSE_MODIFIED_CONCURRENTLY` | Another update was saved first; reload and edit again |
| 500 | `COURSE_UPDATE_FAILED` | Save failed, rolled back, no change |

---

## 3. UC-CRS-04: Organise chapters and lessons

Base: `/api/v1/instructor/courses/{courseId}`. In the API a chapter is a *section*.

Objects:

```json
{
  "id": 1, "title": "Getting started", "description": "…", "position": 1,
  "lessons": [ { "id": 1, "title": "Install JDK", "description": "…", "position": 1 } ]
}
```

A lesson is `{ "id", "title", "description", "position" }`.

### 3.1 Endpoints

| Action | Endpoint | Success | Request body and rules |
|---|---|---|---|
| Load curriculum | `GET {base}/sections` | 200 | — |
| Add chapter | `POST {base}/sections` | 201 | `title` required, at most 200 characters; `description` at most 2,000 |
| Edit chapter | `PATCH {base}/sections/{sectionId}` | 200 | Only sent fields change; `title` cannot be blank |
| Delete chapter | `DELETE {base}/sections/{sectionId}` | 204 | Also removes its lessons and their materials |
| Reorder chapters | `PUT {base}/sections/order` | 200 | `{ "sectionIds": [3, 1, 2] }` lists every chapter id of the course exactly once |
| Add lesson | `POST {base}/sections/{sectionId}/lessons` | 201 | `title` required, at most 200 characters; `description` at most 5,000 |
| Edit lesson | `PATCH {base}/sections/{sectionId}/lessons/{lessonId}` | 200 | Only sent fields change; `title` cannot be blank |
| Delete lesson | `DELETE {base}/sections/{sectionId}/lessons/{lessonId}` | 204 | Also removes its materials |
| Reorder lessons | `PUT {base}/sections/{sectionId}/lessons/order` | 200 | `{ "lessonIds": [5, 4, 6] }` lists every lesson id of that chapter exactly once |

**Responses**

| Action | Body |
|---|---|
| Load curriculum | List of chapters with their lessons, in order |
| Add, edit | The created or updated chapter or lesson |
| Reorder | The list of chapters (or lessons) in the new order |
| Delete | No body |

**Behaviour**

- The curriculum can be changed in every status (DRAFT, PUBLISHED, HIDDEN).
- A new chapter or lesson is added at the end.
- After a delete or a reorder, positions are renumbered from 1 with no gaps and no duplicates.
- Deleting a chapter also deletes its lessons and their materials (UC-CRS-05).
- Each change is applied in one transaction.
- If nothing would change (same values or same order), nothing is saved and the API returns 200 with the unchanged data.

### 3.2 Order of checks

1. Common checks (CC).
2. Validate the request: the input fields, or the complete order list (BR-CRS-0E, BR-CRS-0F).
3. The target chapter or lesson exists and belongs to this course (and to the given chapter for a lesson).
4. Delete only: a PUBLISHED course must still keep at least one lesson (BR-CRS-0G).
5. Nothing changed: return 200.
6. Save (optimistic locking).

### 3.3 Errors (all endpoints above)

| Status | Code | When |
|---|---|---|
| 401 | — | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | Not an Instructor |
| 404 | `COURSE_NOT_FOUND` | Course does not exist |
| 403 | `COURSE_NOT_OWNED` | Course belongs to another instructor |
| 400 | `VALIDATION_FAILED` | Blank title, value too long. `details` lists the invalid fields |
| 400 | `INVALID_ORDER` | An id is missing, repeated, or belongs to another chapter or course |
| 404 | `SECTION_NOT_FOUND` | Chapter does not exist or is not in this course |
| 404 | `LESSON_NOT_FOUND` | Lesson does not exist or is not in this chapter |
| 409 | `COURSE_MUST_KEEP_LESSON` | The delete would leave a PUBLISHED course without any lesson |
| 409 | `CURRICULUM_MODIFIED_CONCURRENTLY` | Another change was saved first; reload and try again |
| 500 | `CURRICULUM_UPDATE_FAILED` | Save failed, rolled back, no change |

---

## 4. UC-CRS-05: Manage lesson materials

Base: `/api/v1/instructor/courses/{courseId}/sections/{sectionId}/lessons/{lessonId}/materials` _(placeholder endpoints, as in the use case)_.

Material object:

```json
{ "id": 21, "title": "Slides week 1", "type": "SLIDES", "sizeBytes": 2048000, "position": 1 }
```

`type` is `VIDEO` (MP4), `PDF` or `SLIDES` (PPT, PPTX). The storage key is not returned.

### 4.1 Endpoints

| Action | Endpoint | Success | Request and rules |
|---|---|---|---|
| List materials | `GET {base}` | 200 | List of materials of the lesson (title, type, size) |
| Add material | `POST {base}` | 201 | `multipart/form-data`: `file` (required), `title` (optional, at most 200 characters, defaults to the file name) |
| Rename material | `PATCH {base}/{materialId}` | 200 | `{ "title": "New title" }`; title cannot be blank, at most 200 characters |
| Delete material | `DELETE {base}/{materialId}` | 204 | Deletes the record, then the file in Object Storage |

Replacing a file means: delete the old material and add a new one.

**File rules (BR-CRS-0I):** allowed types are MP4 video, PDF, PPT and PPTX. Video at most 500 MB, other files at most 50 MB.

### 4.2 Processing

**Common checks for all four endpoints:** CC, then the lesson belongs to the given chapter and course. Materials can be managed in every course status.

**Add**
1. Validate the file: present, type allowed, size within the limit. Validate the title.
2. Upload the file to Object Storage and receive the storage key.
3. Create the material record (lesson, title, type, size, storage key, position at the end) and save it.
4. If the save fails after the upload, delete the uploaded file.

**Rename:** the material exists in this lesson, validate the title, update it. The file is unchanged.

**Delete:** the material exists in this lesson, delete the record, then remove the file from Object Storage. If the file cannot be removed, the API still returns 204 and the file is marked for later cleanup.

### 4.3 Errors

| Status | Code | When |
|---|---|---|
| 401 | — | Not logged in |
| 403 | `INSTRUCTOR_ONLY` | Not an Instructor |
| 404 | `COURSE_NOT_FOUND` | Course does not exist |
| 403 | `COURSE_NOT_OWNED` | Course belongs to another instructor |
| 404 | `LESSON_NOT_FOUND` | Lesson does not exist or is not in this chapter and course |
| 400 | `FILE_REQUIRED` | Add: no file sent |
| 415 | `UNSUPPORTED_FILE_TYPE` | Add: file type not allowed |
| 413 | `FILE_TOO_LARGE` | Add: file over the size limit |
| 400 | `VALIDATION_FAILED` | Title too long, or blank on rename |
| 503 | `STORAGE_UNAVAILABLE` | Add: Object Storage not available, nothing saved |
| 500 | `MATERIAL_SAVE_FAILED` | Add: database save failed; the uploaded file is removed, no material created |
| 404 | `MATERIAL_NOT_FOUND` | Rename or delete: the material is not in this lesson |
| 500 | `MATERIAL_DELETE_FAILED` | Delete: database delete failed, rolled back, the material stays |

---

## 5. Error code index

| Status | Codes |
|---|---|
| 400 | `VALIDATION_FAILED`, `INVALID_ORDER`, `FILE_REQUIRED` |
| 401 | (not logged in) |
| 403 | `INSTRUCTOR_ONLY`, `COURSE_NOT_OWNED` |
| 404 | `COURSE_NOT_FOUND`, `CATEGORY_NOT_FOUND`, `SECTION_NOT_FOUND`, `LESSON_NOT_FOUND`, `MATERIAL_NOT_FOUND` |
| 409 | `CATEGORY_NOT_AVAILABLE`, `FIELD_LOCKED`, `COURSE_MUST_KEEP_LESSON`, `COURSE_MODIFIED_CONCURRENTLY`, `CURRICULUM_MODIFIED_CONCURRENTLY` |
| 413 | `FILE_TOO_LARGE` |
| 415 | `UNSUPPORTED_FILE_TYPE` |
| 500 | `COURSE_CREATE_FAILED`, `COURSE_UPDATE_FAILED`, `CURRICULUM_UPDATE_FAILED`, `MATERIAL_SAVE_FAILED`, `MATERIAL_DELETE_FAILED` |
| 503 | `STORAGE_UNAVAILABLE` |

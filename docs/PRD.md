# Product Requirements Document (PRD) — LearnAnywhere

**Course:** CO3103 – Software Engineering (Semester 261)  
**Product:** LearnAnywhere — Online Learning Platform with Offline PWA & Accessibility Support (Direction 7)  
**Baseline:** Aligned with source implementation (Spring Boot 4.1.2 / Java 25, React 19 / Vite 8, PostgreSQL 17, Flyway V1–V25)  
**Related Documents:** [API Reference](api/API_REFERENCE.md) · [Architecture & API Map](final/ARCHITECTURE_AND_API.md) · [Data Model Summary](final/DATA_MODEL.md) · [Use Cases](use-cases/)

---

## 1. Product Overview & Objectives

LearnAnywhere is a web-based online learning platform enabling learners to discover, enrol in, and study structured courses; instructors to author courses and assessments; and platform administrators to moderate content and accounts.

To address intermittent connectivity and diverse learner needs, the platform incorporates **Direction 7 (Offline-First PWA & Accessibility)**:
1. **Installable PWA shell** for reliable startup under unstable or offline networks.
2. **Offline study and practice** using account-scoped browser storage (IndexedDB) with idempotent synchronization upon reconnection.
3. **Accessible user experience** supporting per-account display preferences (font scale, theme, high contrast), keyboard navigation, and responsive viewports.

---

## 2. Target Users & RBAC Personas

Authorization is permission-based and split into **Platform** and **Course** scopes rather than relying on a global instructor role.

| Persona | Scope & Role Code | How Assigned | Primary Capabilities |
| :--- | :--- | :--- | :--- |
| **Guest** | Unauthenticated | None | Browse/search published courses, view public course details and categories, register, log in, request password reset. |
| **Account / Learner** | Platform `ACCOUNT`, Course `STUDENT` | Every active account; `STUDENT` granted upon `ACTIVE` or `COMPLETED` enrolment | Self-enrol/leave courses, study lessons, track/resume progress, take assessments, sync offline progress/practice, manage profile & accessibility preferences, participate in course discussions. |
| **Course Owner** | Course `COURSE_ADMIN` | Automatically assigned to the creator of a course (`courses.instructor_id`) | Create/edit/publish/hide own courses, manage sections/lessons (while `DRAFT`), manage teaching assistants, create/publish/grade assessments, post announcements & deadline reminders, moderate discussions. |
| **Teaching Assistant** | Course `INSTRUCTOR` | Added to `course_team_members` by the Course Owner | View enrolled learners' progress, moderate lesson discussions, and grade essay attempts (only when `can_grade = true`). |
| **Administrator** | Platform `ADMIN` | Seeded via environment config (`users.platform_role = 'ADMIN'`) | Manage categories (`PUBLIC`/`PRIVATE`), lock/unlock user accounts, hide/restore published courses, resolve content reports, view platform dashboard and immutable audit log. |

---

## 3. Functional Requirements (FR)

### 3.1 User & Authentication (`user` — 8 endpoints)
* **FR-ACC-01 (Registration):** Guests can register with unique `username` (case-insensitive, 3–30 chars), unique `email` (case-sensitive), `displayName`, and strong password (8–72 ASCII chars). Registration returns profile details without issuing tokens.
* **FR-ACC-02 (Login & Token Lifecycle):** Users log in with username or email plus password to receive a stateless JWT access token (15-min TTL, carrying `ver` session version) and an opaque refresh token (7-day TTL, stored as SHA-256 hash). Refresh rotates tokens and detects reuse (revoking all user sessions on reuse). (Implementation note 23/12/2026: only the replay of an already rotated refresh token revokes all sessions; a token revoked by logout, password change or reset, or account lock is only refused.)
* **FR-ACC-03 (Session Revocation):** Changing password, resetting password, or being locked by an Admin atomically increments `users.auth_version` and revokes all refresh tokens, invalidating active access tokens immediately on the next request.
* **FR-ACC-04 (Password Recovery):** Users can request a single-use, 30-minute password reset token (enumeration-safe `202 Accepted`) and reset their password without auto-login.
* **FR-ACC-05 (Rate Limiting):** Public auth endpoints enforce per-identity (5 req/min) and per-IP (60 req/min) limits; password change enforces 5 req/min per user (`429 RATE_LIMIT_EXCEEDED`).

### 3.2 Course Catalogue & Authoring (`course` — 25 endpoints)
* **FR-CRS-01 (Public Catalogue):** Guests and learners can browse, search (keyword on title/description), filter (category, level), and sort (`NEWEST`/`LATEST`) `PUBLISHED` courses, and inspect course outlines without exposing lesson material URLs. (Implementation note 23/12/2026: courses in a `PRIVATE` category are left out of the public list and detail page.)
* **FR-CRS-02 (Category Management):** Admins create categories (`PUBLIC`/`PRIVATE`) and toggle visibility. Categories are never deleted so existing course associations remain valid.
* **FR-CRS-03 (Course Lifecycle & Optimistic Locking):** Any active account can create a `DRAFT` course in a `PUBLIC` category. Metadata and visibility updates require `expectedVersion` (`409 COURSE_VERSION_CONFLICT` on stale writes). Publishing requires at least 1 section and 1 lesson with valid material.
* **FR-CRS-04 (Content Structure & Draft Lock):** Course owners manage chapters (sections) and 4 lesson types (`VIDEO`, `TEXT`, `DOCUMENT`, `SLIDES`), including reordering. External URLs (`thumbnailUrl`, `contentUrl`) must be valid `http`/`https` URLs. Structural/material edits are locked (`409 COURSE_CONTENT_LOCKED`) once published or hidden.
* **FR-CRS-05 (Course Team):** Course owners can add up to 20 active users as teaching assistants, toggle their `can_grade` permission, and remove them. (Implementation note 23/12/2026: assistants are added by account id, e-mail or username; a learner of the course, including one who completed it, cannot be added; assistants read the outline and lesson material without write access and have a list of the courses they assist.)

### 3.3 Learning, Progress & Offline Sync (`learning` — 12 endpoints)
* **FR-LRN-01 (Enrolment):** Active non-admin, non-team users can enrol in `PUBLISHED` courses and leave `ACTIVE` courses (`DROPPED`). Leaving preserves lesson progress; re-enrolling restores it. Completed courses cannot be left. (Implementation note 23/12/2026: a course in a `PRIVATE` category takes no new enrolment (`409 COURSE_NOT_OPEN_FOR_ENROLMENT`); the course team receives `409 COURSE_TEAM_CANNOT_ENROL`.)
* **FR-LRN-02 (Study & Resume):** Enrolled learners view course outlines, open lessons (respecting optional sequential unlock), save playback/reading positions ("latest wins" online), and resume from the last accessed or first incomplete lesson.
* **FR-LRN-03 (Completion & Progress):** Video/Document/Slides lessons auto-complete upon reaching the completion threshold (default 90%); Text lessons complete manually. Course progress percentage is derived dynamically (`floor(completed * 100 / total)`). Completing all lessons transitions enrolment to `COMPLETED` and emits `CourseCompleted`.
* **FR-LRN-04 (Learner Progress Overview):** Course owners and teaching assistants (`course:learners:read`) can view paginated learner progress per course.
* **FR-LRN-05 (Offline Progress Sync):** `POST /api/v1/learning/sync` processes up to 100 queued `SAVE_POSITION` / `COMPLETE_LESSON` operations ordered by `recordedAt`. Idempotency is guaranteed per `(user_id, operation_id)` with SHA-256 payload digest validation (`APPLIED`, `DUPLICATE`, `IGNORED`, `REJECTED`). Offline position sync follows "furthest position wins"; completions are never reverted.

### 3.4 Assessments & Grading (`assessment` — 17 endpoints)
* **FR-ASM-01 (Authoring):** Course owners create `PRACTICE` or `GRADED` assessments (optionally linked to a lesson) with `MULTIPLE_CHOICE` and `ESSAY` questions, edit/delete while `DRAFT`, and publish once at least 1 question exists.
* **FR-ASM-02 (Attempt Execution & Autosave):** Enrolled students start (`201`) or resume (`200`) attempts within `maxAttempts` and server-enforced `deadlineAt` (plus configurable 30s grace period). Draft answers autosave with optimistic `draftRevision` checks. (Implementation note 23/12/2026: a new attempt needs a published course; an open attempt can still be resumed and finished. Learners can list their own attempts (`GET /me/attempts`).)
* **FR-ASM-03 (Submission & Auto-Expiry):** Submitting auto-grades `MULTIPLE_CHOICE` questions. Attempts with essays enter `SUBMITTED`; otherwise `GRADED`. A scheduled job auto-submits expired open attempts using their latest saved draft (`auto_submitted = true`). The expiry job applies to every assessment. (Changed by owner decision 21/12/2026: the former `publish-grades` step, which auto-submitted open attempts and answered `409 UNGRADED_ATTEMPTS_REMAIN`, was removed.)
* **FR-ASM-04 (Grading & Result Policy):** Course owners and permitted assistants (`can_grade = true`) grade essays with feedback under pessimistic `NOWAIT` locking. Once an attempt is no longer `IN_PROGRESS` its student sees the score and per-question points at once, in every mode; an attempt with an ungraded essay stays `SUBMITTED` and shows the points scored so far. `PRACTICE` results also reveal the keys and explanations; `GRADED` results never do. Regrading remains possible after the student has seen the score. (Changed by owner decision 21/12/2026: the former "publish grades" step was removed; this departs from the original SRS and API contract, which hid `GRADED` results until publication.) (Implementation note 23/12/2026: a grade carries the `expectedVersion` the grader read (`409 GRADE_VERSION_CONFLICT`), and nobody can grade their own attempt.)

### 3.5 Offline Practice Guard (`offline` — 2 endpoints)
* **FR-OFF-01 (Practice Package Download):** Active, enrolled learners can download `PUBLISHED` `PRACTICE` assessments (with keys and explanations) for offline self-grading. `GRADED` assessments are strictly blocked (`403 OFFLINE_GRADED_DOWNLOAD_FORBIDDEN`). (Implementation note 23/12/2026: download and sync are refused with `COURSE_NOT_AVAILABLE` while the course is not published.)
* **FR-OFF-02 (Offline Practice Sync):** `POST /api/v1/offline/sync` accepts up to 100 offline practice attempts, deduplicating by `(student_id, local_attempt_id)`. Client scores are validated for range but never stored as official grades (`score = null`). `GRADED` submissions are rejected per item (`OFFLINE_GRADED_SUBMISSION_FORBIDDEN`).

### 3.6 Interaction & Notifications (`interaction` — 17 endpoints)
* **FR-INT-01 (Lesson Discussions):** Course participants (enrolled learners, course team, admins) can read, post, reply (1 level), edit own comments, and soft-delete comments (author or moderator with `discussion:moderate`).
* **FR-INT-02 (Content Reports):** Participants can report visible comments (max 1 `OPEN` report per reporter/comment; cannot report own comment).
* **FR-INT-03 (Announcements & Deadline Reminders):** Course owners publish announcements and schedule deadline reminders (delivered automatically within a 24h window via `FOR UPDATE SKIP LOCKED` claims). (Implementation note 23/12/2026: a hidden course refuses announcements and reminder changes (`409 COURSE_HIDDEN`), and a due time must be later than one scan interval, one hour by default (`400 DEADLINE_TOO_SOON`).)
* **FR-INT-04 (Notifications & Preferences):** Users receive in-app notifications (comment replies/removals, report resolutions, announcements, reminders, course hidden, account status, course completed), mark them read, and configure switches (`deadlineReminders`, `courseAnnouncements`, `emailEnabled`).

### 3.7 Administration & Moderation (`admin` — 9 endpoints)
* **FR-ADM-01 (Account Moderation):** Admins search users and lock/unlock non-admin accounts (cannot lock self or other admins), immediately revoking locked users' sessions.
* **FR-ADM-02 (Course Moderation):** Admins search courses across all statuses, hide `PUBLISHED` courses (`hidden_by_admin = true`), and restore admin-hidden courses. (Implementation note 23/12/2026: an administrator can also hide a course that its owner had already hidden; a restore always publishes it.)
* **FR-ADM-03 (Report Resolution):** Admins review `OPEN` reports and either remove the reported comment (`RESOLVED`) or dismiss the report (`DISMISSED`) with optimistic locking.
* **FR-ADM-04 (Dashboard & Audit Log):** Admins view real-time enrolment/completion metrics and query an append-only audit log recording all moderation and category actions.

### 3.8 Accessibility & PWA (`accessibility` — 3 endpoints + Frontend PWA)
* **FR-A11Y-01 (Display Preferences):** Authenticated users can read, update (with optional `expectedRevision` optimistic concurrency), and reset `fontScale` (80–150%), `theme` (`LIGHT`/`DARK`), and `highContrast` (boolean).
* **FR-A11Y-02 (UI Accessibility):** Core web flows support keyboard-only navigation, visible focus states, semantic landmarks/labels, and responsive layouts across mobile/desktop viewports.
* **FR-PWA-01 (Offline Shell & Storage):** Production builds register a Service Worker (`sw.js`) with web manifest (`manifest.webmanifest`) to cache the app shell and store downloaded text lessons, practice packages, and sync queues in account-scoped IndexedDB.

---

## 4. Non-Functional Requirements (NFR)

| Category | Requirement | Implementation / Target |
| :--- | :--- | :--- |
| **Architecture** | Modular Monolith with enforced boundaries | 8 Spring Modulith modules verified by `ModularityTests`; cross-module access strictly via public APIs and transactional events (`event_publication`). |
| **Security** | Stateless auth, password safety, RBAC, XSS/URL hygiene | BCrypt password hashing; HS256 JWT + SHA-256 refresh/reset token hashes; RFC 9457 Problem Details errors; strict `http`/`https` URL validation; `ApiPermissionMatrixMvcTest` covering all endpoints. |
| **Reliability & Data Integrity** | Safe concurrent edits & idempotent retries | Optimistic locking (`@Version` / `expectedVersion` / `draftRevision`), pessimistic locks (`FOR UPDATE`, `NOWAIT`, `SKIP LOCKED`), Flyway V1–V25 (`ddl-auto: none`), transactional outbox event replay. |
| **Usability & Accessibility** | WCAG-aligned display & keyboard support | Per-account theme/contrast/font-scale persistence; keyboard-navigable core flows; responsive mobile/desktop UI. |
| **Maintainability** | Automated verification & reproducible setup | JUnit/PostgreSQL test suite (1,327 tests, `clean verify` on PostgreSQL 17, December 2026), Playwright E2E/UI/PWA specs, Docker Compose configuration, manual API seed script. |

---

## 5. Current Scope Status & Explicit Boundaries

To maintain transparency between specification and delivered software:

| Area | Backend API | Browser UI (React) | Notes / Known Limits |
| :--- | :---: | :---: | :--- |
| User, Auth & Account Settings | Implemented (8) | Implemented | Email delivery uses a debug logging stub (no live SMTP adapter). |
| Course Catalogue & Authoring | Implemented (25) | Implemented | Lesson media uses external `http`/`https` URLs (no object storage upload). |
| Learning & Progress Sync | Implemented (12) | Implemented | Real-backend offline lesson sync UI run pending full measurement. |
| Assessments & Grading | Implemented (17) | Implemented | Verified via real backend (`01-happy-path`) and mocked UI (`04-assessment-ui`). |
| Offline Practice & PWA Shell | Implemented (2) | Implemented | Production app-shell offline reload verified (`05-pwa-shell`); install-prompt evidence pending. |
| Accessibility Preferences | Implemented (3) | Implemented | Keyboard & viewport checks passed (`04-a11y-responsive`); screen-reader audit pending. |
| Administration & Audit | Implemented (9) | Implemented | Covers users, courses, categories, reports, and audit log. |
| Interaction (Discussion, Notifications, Announcements, Reminders) | Implemented (17) | Implemented | Browser pages verified only against a mocked API (`07-community`). |

Known differences between the requirements and the implementation are recorded as KI-FINAL-27 in [known issues](qa/KNOWN_ISSUES.md).
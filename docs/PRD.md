# Product Requirements Document (PRD) — LearnAnywhere

**Course:** CO3103 – Software Engineering (Semester 261)  
**Product:** LearnAnywhere — Online Learning Platform with Offline PWA & Accessibility Support (Direction 7)  
**Baseline:** Describes the behaviour implemented in the source (Spring Boot 4.1.2 / Java 25, React 19 / Vite 8, PostgreSQL 17, Flyway V1–V25). Owner decision of 23/12/2026: where an earlier requirement differed from the code, the code is the reference. What is not built is listed in §5. The course SRS, kept outside this repository, was not updated and still differs.  
**Related Documents:** [API Reference](api/API_REFERENCE.md) · [Architecture & API Map](final/ARCHITECTURE_AND_API.md) · [Data Model Summary](final/DATA_MODEL.md) · [Use Cases](use-cases/)

---

## 1. Product Overview & Objectives

LearnAnywhere is a web-based online learning platform enabling learners to discover, enrol in, and study structured courses; instructors to author courses and assessments; and platform administrators to moderate content and accounts.

To address intermittent connectivity and diverse learner needs, the platform incorporates **Direction 7 (Offline-First PWA & Accessibility)**:
1. **Installable PWA shell** for reliable startup under unstable or offline networks.
2. **Offline study and practice** using account-scoped browser storage (IndexedDB) with idempotent synchronization upon reconnection.
3. **Accessibility support** through per-account display preferences (text size, light/dark theme, higher contrast), keyboard use with visible focus and a skip link, and layouts for mobile and desktop widths. Media captions and transcripts are not provided (§5).

---

## 2. Target Users & RBAC Personas

Authorization is permission-based. An account stores one platform role, `USER` or `ADMIN` (`users.platform_role`); every signed-in account also holds the implicit `ACCOUNT` role. There is no instructor account type: the course roles `COURSE_ADMIN` (owner), `INSTRUCTOR` (teaching assistant) and `STUDENT` (enrolled learner) are derived per course from ownership, team membership and enrolment.

| Persona | Scope & Role Code | How Assigned | Primary Capabilities |
| :--- | :--- | :--- | :--- |
| **Guest** | Unauthenticated | None | Browse/search published courses, view public course details and categories, register, log in, request password reset. |
| **Account / Learner** | Platform `USER` (holds `ACCOUNT`), Course `STUDENT` | Every active account; `STUDENT` while the enrolment is `ACTIVE` or `COMPLETED` | Create courses, self-enrol/leave, study lessons, track/resume progress, take assessments, view own results, sync offline progress/practice, manage profile and display preferences, participate in course discussions. |
| **Course Owner** | Course `COURSE_ADMIN` | Automatically assigned to the creator of a course (`courses.instructor_id`) | Create/edit/publish/hide own courses, manage sections/lessons (while `DRAFT`), manage teaching assistants, create/edit/publish assessments (owner only), grade, post announcements and deadline reminders, moderate discussions. |
| **Teaching Assistant** | Course `INSTRUCTOR` | Added by the Course Owner | List the courses they assist, read the outline and lesson material, view enrolled learners' progress and moderate lesson discussions; with `can_grade = true` also view the course's assessments and submissions and grade essay attempts. No authoring of content or assessments. |
| **Administrator** | Platform `ADMIN` | Seeded via environment config (`users.platform_role = 'ADMIN'`) | Manage categories (`PUBLIC`/`PRIVATE`), lock/unlock user accounts, hide/restore published courses, resolve content reports, view platform dashboard and immutable audit log. |

---

## 3. Functional Requirements (FR)

### 3.1 User & Authentication (`user` — 8 endpoints)
* **FR-ACC-01 (Registration):** Guests can register with unique `username` (case-insensitive, 3–30 chars), unique `email` (case-sensitive), `displayName`, and a password of 8–72 ASCII chars with at least one uppercase letter, one digit and one special character. Registration returns the profile and no token; the user then logs in.
* **FR-ACC-02 (Login & Token Lifecycle):** Users log in with username or email plus password and receive a stateless JWT access token (15-min TTL, carrying the `ver` session version) and an opaque refresh token (7-day TTL, stored as SHA-256 hash). Refresh rotates the refresh token. Replaying an already rotated refresh token revokes every refresh token of the user; access tokens already issued stay valid until they expire. A token revoked by logout, password change or reset, or account lock is only refused. Logout revokes the presented refresh token; the web client forgets its session before it calls the server.
* **FR-ACC-03 (Session Revocation):** Changing the password, resetting it, or being locked by an Admin increments `users.auth_version` and revokes all refresh tokens, so active access tokens are rejected on the next request. Locking also invalidates outstanding password reset tokens.
* **FR-ACC-04 (Password Recovery):** Users can request a single-use, 30-minute password reset token (enumeration-safe `202 Accepted`) and reset their password without auto-login. E-mail delivery is a logging stub, so no message reaches the user yet.
* **FR-ACC-05 (Rate Limiting):** Public auth endpoints enforce per-identity (5 req/min) and per-IP (60 req/min) limits; password change enforces 5 req/min per user (`429 RATE_LIMIT_EXCEEDED`).

### 3.2 Course Catalogue & Authoring (`course` — 25 endpoints)
* **FR-CRS-01 (Public Catalogue):** Guests and learners can browse, search (keyword on title/description), filter (category, level) and sort (`NEWEST`/`LATEST`) `PUBLISHED` courses, and inspect course outlines without exposing lesson material URLs. Courses in a `PRIVATE` category are left out of the public list and detail page.
* **FR-CRS-02 (Category Management):** Admins create categories (`PUBLIC`/`PRIVATE`) and toggle visibility. Categories are never deleted so existing course associations remain valid.
* **FR-CRS-03 (Course Lifecycle & Optimistic Locking):** Any active account can create a `DRAFT` course in a `PUBLIC` category. Metadata and visibility updates require `expectedVersion` (`409 COURSE_VERSION_CONFLICT` on stale writes). Publishing requires at least 1 section and 1 lesson with valid material.
* **FR-CRS-04 (Content Structure & Draft Lock):** Course owners manage chapters (sections) and 4 lesson types (`VIDEO`, `TEXT`, `DOCUMENT`, `SLIDES`), including reordering. External URLs (`thumbnailUrl`, `contentUrl`) must be valid `http`/`https` URLs. Structural/material edits are locked (`409 COURSE_CONTENT_LOCKED`) once published or hidden.
* **FR-CRS-05 (Course Team):** Course owners add up to 20 (configurable) active accounts as teaching assistants by account id, e-mail (matched exactly, case-sensitive) or username (case-insensitive), toggle `can_grade`, and remove them. The owner and a learner of the course, including one who completed it, cannot be added. Assistants have read-only access to the outline and lesson material and a list of the courses they assist.

### 3.3 Learning, Progress & Offline Sync (`learning` — 12 endpoints)
* **FR-LRN-01 (Enrolment):** Active accounts that are neither `ADMIN` nor on the course team can enrol in `PUBLISHED` courses and leave `ACTIVE` ones (`DROPPED`). Leaving preserves lesson progress; re-enrolling restores it. Completed courses cannot be left. A course in a `PRIVATE` category takes no new enrolment (`409 COURSE_NOT_OPEN_FOR_ENROLMENT`); the course team receives `409 COURSE_TEAM_CANNOT_ENROL`.
* **FR-LRN-02 (Study & Resume):** Enrolled learners view course outlines, open lessons (respecting optional sequential unlock), save playback/reading positions ("latest wins" online), and resume from the last accessed or first incomplete lesson.
* **FR-LRN-03 (Completion & Progress):** Video/Document/Slides lessons auto-complete upon reaching the completion threshold (default 90%); Text lessons complete manually. Course progress percentage is derived dynamically (`floor(completed * 100 / total)`). Completing all lessons transitions enrolment to `COMPLETED` and emits `CourseCompleted`.
* **FR-LRN-04 (Learner Progress Overview):** Course owners and teaching assistants (`course:learners:read`) can view paginated learner progress per course.
* **FR-LRN-05 (Offline Progress Sync):** `POST /api/v1/learning/sync` processes up to 100 queued `SAVE_POSITION` / `COMPLETE_LESSON` operations ordered by `recordedAt`. Idempotency is guaranteed per `(user_id, operation_id)` with SHA-256 payload digest validation (`APPLIED`, `DUPLICATE`, `IGNORED`, `REJECTED`). Offline position sync follows "furthest position wins"; completions are never reverted.

### 3.4 Assessments & Grading (`assessment` — 17 endpoints)
* **FR-ASM-01 (Authoring):** Only the course owner (not teaching assistants) creates `PRACTICE` or `GRADED` assessments (optionally linked to a lesson) with single-answer `MULTIPLE_CHOICE` and `ESSAY` questions, edits settings and adds, edits or deletes questions while `DRAFT`, and publishes once at least 1 question exists. A published assessment is locked (`409 ASSESSMENT_LOCKED`) and cannot return to `DRAFT`, so attempts refer to the published questions directly.
* **FR-ASM-02 (Attempt Execution & Autosave):** Enrolled students start (`201`) or resume (`200`) attempts within `maxAttempts` and the server-enforced `deadlineAt` (plus a configurable 30s grace period). Draft answers autosave with optimistic `draftRevision` checks. A new attempt needs a published course; an open attempt can still be resumed and finished. Learners can list their own attempts (`GET /me/attempts`).
* **FR-ASM-03 (Submission & Auto-Expiry):** Submitting auto-grades `MULTIPLE_CHOICE` questions. An attempt with essays is `SUBMITTED` until every essay is graded; otherwise it is `GRADED`. A scheduled job auto-submits expired open attempts of every assessment from their latest saved draft (`auto_submitted = true`).
* **FR-ASM-04 (Grading & Result Policy):** The course owner and assistants with `can_grade = true` grade essays with feedback under pessimistic `NOWAIT` locking; a grade carries the `expectedVersion` the grader read (`409 GRADE_VERSION_CONFLICT`), and nobody grades their own attempt. There is no grade publication step: once an attempt is no longer `IN_PROGRESS` its student sees the score and per-question points at once, and a `SUBMITTED` attempt shows the points scored so far. `PRACTICE` results also reveal keys and explanations; `GRADED` results never do. Regrading remains possible after the student has seen the score; it is not audited and the student is not notified.

### 3.5 Offline Practice Guard (`offline` — 2 endpoints)
* **FR-OFF-01 (Practice Package Download):** Active, enrolled learners can download `PUBLISHED` `PRACTICE` assessments for offline use. The package contains the answer keys and explanations, and the learner's answers are checked on the device. `GRADED` assessments are refused (`403 OFFLINE_GRADED_DOWNLOAD_FORBIDDEN`). Download and sync are refused with `COURSE_NOT_AVAILABLE` while the course is not published.
* **FR-OFF-02 (Offline Practice Sync):** `POST /api/v1/offline/sync` accepts up to 100 offline practice attempts, deduplicating by `(student_id, local_attempt_id)`. Client scores are validated for range but never stored as official grades (`score = null`). `GRADED` submissions are rejected per item (`OFFLINE_GRADED_SUBMISSION_FORBIDDEN`).

### 3.6 Interaction & Notifications (`interaction` — 17 endpoints)
* **FR-INT-01 (Lesson Discussions):** Course participants (enrolled learners, course team, admins) can read, post, reply (1 level), edit own comments, and soft-delete comments (author or moderator with `discussion:moderate`).
* **FR-INT-02 (Content Reports):** Participants can report visible comments (max 1 `OPEN` report per reporter/comment; cannot report own comment).
* **FR-INT-03 (Announcements & Deadline Reminders):** Course owners publish announcements and schedule deadline reminders, delivered automatically within a 24h window (`FOR UPDATE SKIP LOCKED` claims). A hidden course refuses announcements and reminder changes (`409 COURSE_HIDDEN`), and a due time must be later than one scan interval, one hour by default (`400 DEADLINE_TOO_SOON`).
* **FR-INT-04 (Notifications & Preferences):** Users receive in-app notifications (comment replies/removals, report resolutions, announcements, reminders, course hidden, account status, course completed), mark them read, and configure switches (`deadlineReminders`, `courseAnnouncements`, `emailEnabled`). The e-mail channel is a logging stub.

### 3.7 Administration & Moderation (`admin` — 9 endpoints)
* **FR-ADM-01 (Account Moderation):** Admins search users and lock/unlock non-admin accounts (cannot lock self or other admins), immediately revoking locked users' sessions.
* **FR-ADM-02 (Course Moderation):** Admins search courses across all statuses, hide `PUBLISHED` courses and courses their owner has hidden (`hidden_by_admin = true`), and restore admin-hidden courses. A restore always publishes the course.
* **FR-ADM-03 (Report Resolution):** Admins review `OPEN` reports and either remove the reported comment (`RESOLVED`) or dismiss the report (`DISMISSED`) with optimistic locking.
* **FR-ADM-04 (Dashboard & Audit Log):** Admins view real-time enrolment/completion metrics and query an append-only audit log recording all moderation and category actions.

### 3.8 Accessibility & PWA (`accessibility` — 3 endpoints + Frontend PWA)
* **FR-A11Y-01 (Display Preferences):** Authenticated users can read, update (with optional `expectedRevision` optimistic concurrency) and reset `fontScale` (80–150%), `theme` (`LIGHT`/`DARK`) and `highContrast` (boolean). The web client applies them as text size, colour theme and, for higher contrast, a stronger focus outline, thicker link underlines and card borders.
* **FR-A11Y-02 (UI Accessibility):** The web client provides a "Skip to content" link, visible focus outlines, a main landmark and responsive layouts. Automated checks cover keyboard login, a basic landmark and button-label audit and horizontal overflow on the public auth and catalogue pages and `/admin` (`04-a11y-responsive`). No screen-reader test or WCAG conformance audit has been done.
* **FR-PWA-01 (Offline Shell & Storage):** Production builds register a Service Worker (`sw.js`) with a web manifest (`manifest.webmanifest`). On install it caches the app shell and every build chunk listed in `asset-manifest.json`, so screens not yet visited also open after a reload without a network. Downloaded text lessons, practice packages and sync queues are stored in account-scoped IndexedDB; video and other external media are not cached.

---

## 4. Non-Functional Requirements (NFR)

| Category | Requirement | Implementation / Target |
| :--- | :--- | :--- |
| **Architecture** | Modular Monolith with enforced boundaries | 8 Spring Modulith modules verified by `ModularityTests`; cross-module access strictly via public APIs and transactional events (`event_publication`). |
| **Security** | Stateless auth, password safety, RBAC, XSS/URL hygiene | BCrypt password hashing; HS256 JWT + SHA-256 refresh/reset token hashes; RFC 9457 Problem Details errors; strict `http`/`https` URL validation; `ApiPermissionMatrixMvcTest` covering all endpoints. |
| **Reliability & Data Integrity** | Safe concurrent edits & idempotent retries | Optimistic locking (`@Version` / `expectedVersion` / `draftRevision`), pessimistic locks (`FOR UPDATE`, `NOWAIT`, `SKIP LOCKED`), Flyway V1–V25 (`ddl-auto: none`), transactional outbox event replay. |
| **Usability & Accessibility** | Display preferences and keyboard support | Per-account theme/contrast/font-scale persistence; skip link and visible focus; responsive mobile/desktop UI. WCAG conformance is not claimed. |
| **Maintainability** | Automated verification & reproducible setup | JUnit/PostgreSQL test suite, Playwright core, mocked-API and PWA specs, Docker Compose configuration, manual API seed script. Results of 23/12/2026 are in the [test report](qa/TEST_REPORT.md). |

---

## 5. Current Scope Status & Explicit Boundaries

To maintain transparency between specification and delivered software:

| Area | Backend API | Browser UI (React) | Notes / Known Limits |
| :--- | :---: | :---: | :--- |
| User, Auth & Account Settings | Implemented (8) | Implemented | Email delivery uses a logging stub (no SMTP adapter); the password reset flow is not verified end to end. |
| Course Catalogue & Authoring | Implemented (25) | Implemented (includes the teaching assistant screens under `/instructor/assisted`) | Lesson media uses external `http`/`https` URLs (no upload). |
| Learning & Progress Sync | Implemented (12) | Implemented | Real-backend offline lesson sync UI run pending full measurement. |
| Assessments & Grading | Implemented (17) | Implemented (includes the grading queue and `/results`) | Verified on a real backend (`01-happy-path`) and with mocked-API specs (`04-assessment-ui`, `08-teaching`). |
| Offline Practice & PWA Shell | Implemented (2) | Implemented | Offline reload and offline availability of all chunks verified on a production build (`05-pwa-shell`); install-prompt evidence pending. |
| Accessibility Preferences | Implemented (3) | Implemented | Keyboard and viewport checks passed (`04-a11y-responsive`); no screen-reader or WCAG audit. |
| Administration & Audit | Implemented (9) | Implemented | Covers users, courses, categories, reports, and audit log. |
| Interaction (Discussion, Notifications, Announcements, Reminders) | Implemented (17) | Implemented | Browser pages verified only against a mocked API (`07-community`); deadline reminder delivery is not verified end to end. |

### Out of scope / future work (not delivered)

* Multiple-answer multiple-choice questions and other question types.
* A pass threshold or pass/fail status.
* Grade publication modes (hidden, automatic, after approval).
* Captions and transcripts for video, and a screen-reader/WCAG audit.
* Real e-mail delivery and lesson media upload.

Open defects and accepted limits are recorded in [known issues](qa/KNOWN_ISSUES.md).
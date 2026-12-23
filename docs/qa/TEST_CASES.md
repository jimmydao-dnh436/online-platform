# Test Case Specification — LearnAnywhere

**Baseline Date:** 12 December 2026  
**Target Release:** Modular Monolith Backend (Spring Boot 4.1.2 / PostgreSQL 17 / Flyway V1–V25) + React 19 / Vite 8 PWA Frontend  
**Related Documents:** [PRD](../PRD.md) · [Test Report](TEST_REPORT.md) · [Known Issues](KNOWN_ISSUES.md) · [Advanced Evaluation](../final/ADVANCED_EVALUATION.md)

---

## 1. Verification Summary

| Test Layer | Scope / Tooling | Total Cases | Result (23 Dec 2026) | Environment |
| :--- | :--- | :---: | :---: | :--- |
| **Backend Automated Suite** | JUnit 5, MockMvc, Spring Modulith (`ModularityTests`), RBAC Matrix (`ApiPermissionMatrixMvcTest`), PostgreSQL 17 concurrency & migration tests | 1,327 | **1,327 Passed** (0 failed, 0 skipped) | Fresh PostgreSQL 17 (`clean verify`) |
| **Frontend E2E (Core)** | Playwright (`01-happy-path`, `02-authz-negative`, `03-offline-sync`, `04-a11y-responsive`) | 11 | **11 Passed** | Real backend + fresh PostgreSQL 17 |
| **Frontend UI (mocked API)** | Playwright (`04-assessment-ui`, `06-offline-session`, `07-community`, `08-teaching`) | 21 | **21 Passed** | Vite dev server (port 5174, mocked API) |
| **Frontend PWA Shell** | Playwright (`05-pwa-shell.spec.ts`) | 2 | **2 Passed** | Production build (`vite preview`, port 5176) |
| **HTTP spot checks** | Selected requests against the running backend | 51 | **51 Passed** | Real backend |

Results were reported by the team on 23 December 2026. Not verified: upgrading a database that already holds data to V25, building and running the Docker images, the password reset flow end to end and deadline reminders end to end. `04-a11y-responsive` writes screenshots into the tracked folder `docs/qa/evidence/`. Older runs are in the [Test Report](TEST_REPORT.md).

---

## 2. Detailed Test Cases

### 2.1 Account, Authentication & RBAC (`user`, `shared.security.rbac`)

| TC-ID | Req | Scenario | Preconditions | Steps | Expected Result | Layer & Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-ACC-01** | FR-ACC-01 | Register new user account | Unique username & email | `POST /api/v1/auth/register` with valid payload (password 8–72 ASCII chars). | `201 Created` with `ProfileResponse` (`platformRole: USER`, `status: ACTIVE`); no token issued. | BE + E2E (`01-happy-path`) — **PASS** |
| **TC-ACC-02** | FR-ACC-01 | Reject duplicate email / username (username case-insensitive) | Existing active user | Register again with same email or differently cased username. | `409 EMAIL_ALREADY_EXISTS` or `409 USERNAME_ALREADY_EXISTS` (RFC 9457 Problem Details). | BE (`RegisterServiceTest`) — **PASS** |
| **TC-ACC-03** | FR-ACC-02 | Login, token refresh rotation & reuse detection | Registered active user | 1. `POST /auth/login` -> get pair 1.<br>2. `POST /auth/refresh` -> get pair 2.<br>3. Replay refresh token 1. | Step 1–2: `200 OK`. Step 3: `401 INVALID_REFRESH_TOKEN` and all active refresh tokens of the user are revoked. | BE (`AuthFlowIntegrationTest`) — **PASS** |
| **TC-ACC-04** | FR-ACC-03 | Immediate JWT revocation on password change / reset / lock | Logged-in user holding valid access token | 1. Change password (`PUT /auth/me/password`) or Admin locks account.<br>2. Call `GET /auth/me` with old access token. | `users.auth_version` increments; step 2 fails immediately with `401 TOKEN_REVOKED` (or `ACCOUNT_LOCKED`). | BE (`AccountStateFilter`) — **PASS** |
| **TC-ACC-05** | FR-ACC-05 | Rate limiting on public auth endpoints | Fresh rate-limit window | Send 6 consecutive `POST /auth/login` requests for the same IP + identifier within 1 minute. | First 5 processed normally; 6th rejected with `429 RATE_LIMIT_EXCEEDED`. | BE (`RateLimitFilter`) — **PASS** |
| **TC-ACC-06** | NFR-SEC | Endpoint RBAC matrix & UI route guards | Guest, `USER`, `ADMIN` accounts | 1. Run `ApiPermissionMatrixMvcTest` across all 93 endpoints.<br>2. Guest visits `/learn` & `/admin`; `USER` visits `/admin`. | All endpoints enforce exact RBAC permissions; UI redirects Guest to `/auth/login` and shows `403` to `USER` on `/admin`. | BE + E2E (`02-authz-negative`) — **PASS** |

---

### 2.2 Course Catalogue, Authoring & Team (`course`)

| TC-ID | Req | Scenario | Preconditions | Steps | Expected Result | Layer & Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-CRS-01** | FR-CRS-01 | Public catalogue search & detail without material leak | At least 1 `PUBLISHED` and 1 `DRAFT` course | 1. `GET /api/v1/courses?keyword=...`<br>2. `GET /api/v1/courses/{slug}` | Only `PUBLISHED` courses appear; detail returns outline without `contentUrl` or `content`; `DRAFT` slug returns `404 COURSE_NOT_FOUND`. | BE + E2E (`01-happy-path`) — **PASS** |
| **TC-CRS-02** | FR-CRS-03 | Publish validation & optimistic version conflict | Owner has a `DRAFT` course | 1. Attempt publish with 0 lessons.<br>2. Add section + valid lesson, publish with `expectedVersion`.<br>3. Submit metadata `PATCH` with stale `expectedVersion`. | Step 1: `409 COURSE_NOT_READY_TO_PUBLISH`.<br>Step 2: `200 OK`, status `PUBLISHED`.<br>Step 3: `409 COURSE_VERSION_CONFLICT`. | BE + E2E (`01-happy-path`) — **PASS** |
| **TC-CRS-03** | FR-CRS-04 | Content structure lock after publish | `PUBLISHED` course | Owner attempts to add/edit/delete/reorder a section or lesson. | Rejected with `409 COURSE_CONTENT_LOCKED`. | BE (`CourseContentLockPostgresTest`) — **PASS** |
| **TC-CRS-04** | FR-CRS-04 | Reject unsafe lesson/thumbnail URLs | Owner editing `DRAFT` course | Submit `thumbnailUrl` or `contentUrl` with `javascript:alert(1)` scheme. | Rejected with `400 VALIDATION_ERROR`. | BE (`HttpUrls` validation) — **PASS** |
| **TC-CRS-05** | FR-CRS-05 | Course team management & concurrency cap | Owner of a course; active user | Add TA by account id, e-mail (case-sensitive) or username (`canGrade: true`), toggle `canGrade`, attempt to add owner or exceed `max-members` concurrently. | Valid add returns `201`; owner add returns `409 CANNOT_ADD_OWNER`; adding a learner of the course returns `409 TEAM_USER_ENROLLED`; concurrent adds serialized via `FOR UPDATE` without exceeding limit. | BE (`CourseTeamService`) — **PASS** |

---

### 2.3 Learning, Progress & Offline Progress Sync (`learning`)

| TC-ID | Req | Scenario | Preconditions | Steps | Expected Result | Layer & Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-LRN-01** | FR-LRN-01 | Self-enrol, leave & re-enrol preserving progress | `PUBLISHED` course; active `USER` | 1. `POST /learning/courses/{id}/enrolment`.<br>2. Complete lesson 1.<br>3. `DELETE .../enrolment`.<br>4. Re-enrol. | Step 1: `201`. Step 3: `204` (status `DROPPED`). Step 4: `200`, previous lesson completion preserved. Admin gets `403 ENROLMENT_FORBIDDEN`; the course team gets `409 COURSE_TEAM_CANNOT_ENROL`. | BE + E2E (`01-happy-path`, `02-authz-negative`) — **PASS** |
| **TC-LRN-02** | FR-LRN-02, 03 | Online position save, auto-completion & course completion | Enrolled learner in course with video (600s) & text lessons | 1. `PUT .../position` with `positionSeconds: 550` (>= 90%).<br>2. `POST .../complete` on final text lesson.<br>3. `GET .../resume` and `GET .../progress`. | Video auto-completes; final lesson transitions enrolment to `COMPLETED` (100%) and publishes `CourseCompleted` event. | BE + E2E (`01-happy-path`) — **PASS** |
| **TC-LRN-03** | FR-LRN-05 | Offline sync: furthest-wins & idempotent replay | Enrolled learner at 400s online | 1. `POST /learning/sync` with `op1` (200s) and `op2` (570s + complete).<br>2. Replay exact same `op2` (lost-ACK simulation).<br>3. Replay `op2` ID with modified payload. | Step 1: `op1` -> `IGNORED`, `op2` -> `APPLIED`.<br>Step 2: `DUPLICATE` (`previousStatus: APPLIED`), no duplicate DB write.<br>Step 3: `REJECTED` (`OPERATION_ID_REUSED`). | BE (`SyncAtomicityPostgresTest`) + E2E (`03-offline-sync`) — **PASS** |
| **TC-LRN-04** | FR-LRN-05 | Cross-account receipt isolation | Learner A & Learner B enrolled | Learner A syncs `operationId = X`; Learner B syncs `operationId = X`. | Both succeed independently because receipt PK is `(user_id, operation_id)`. | BE (`OfflineSyncServiceTest`) — **PASS** |

---

### 2.4 Assessments & Grading (`assessment`)

| TC-ID | Req | Scenario | Preconditions | Steps | Expected Result | Layer & Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-ASM-01** | FR-ASM-01 | Author & publish assessment (MC + Essay) | Course owner | Create `DRAFT` `GRADED` assessment as the course owner (a teaching assistant is refused) -> add MC & Essay questions -> `POST .../publish`. | `totalPoints` recomputed; publish succeeds (`200`); subsequent edits fail with `409 ASSESSMENT_LOCKED`. | BE + E2E (`01-happy-path`) — **PASS** |
| **TC-ASM-02** | FR-ASM-02 | Concurrent `startAttempt` respects `maxAttempts` | Published assessment with `maxAttempts = 1` | Fire concurrent `POST /assessments/{id}/attempts` requests for the same student. | Serialized via `FOR UPDATE` on assessment row; only 1 attempt created (`201`), concurrent/subsequent call resumes (`200`) or returns `403 MAX_ATTEMPTS_EXCEEDED`. | BE (`AssessmentPostgresTest`) — **PASS** |
| **TC-ASM-03** | FR-ASM-02, 03 | Autosave draft concurrency & deadline auto-expiry | Open timed attempt | 1. `PUT /attempts/{id}/answers` with `revision: 0` then stale `revision: 0`.<br>2. Advance clock past `deadlineAt + grace` and run `AttemptExpiryService`. | Stale autosave returns `409 DRAFT_REVISION_CONFLICT`; expiry job submits saved draft with `auto_submitted = true`. | BE (`AssessmentPostgresTest`) — **PASS** |
| **TC-ASM-04** | FR-ASM-04 | Partial essay grading, `NOWAIT` lock & result visibility | `SUBMITTED` `GRADED` attempt with 1 MC + 1 Essay | 1. Student calls `GET /attempts/{id}/result` while the essay is ungraded.<br>2. Owner/TA (`can_grade=true`) reads `GET .../grading` and grades the essay (`PUT .../grade` with its `version` as `expectedVersion`).<br>3. Student calls `GET .../result` again. | Step 1: status `SUBMITTED`, partial `totalScore` (MC points), essay `earnedPoints` null, keys hidden.<br>Step 2: status becomes `GRADED`.<br>Step 3: full score and feedback shown; keys stay hidden for `GRADED`. (Updated for owner decision 21/12/2026: no publish step; the earlier PASS refers to the old flow, so the E2E and UI specs must be rerun.) | BE + E2E (`01-happy-path`) + UI (`04-assessment-ui`) — **Needs rerun** |

---

### 2.5 Offline Practice Guard & PWA (`offline` + Direction 7)

| TC-ID | Req | Scenario | Preconditions | Steps | Expected Result | Layer & Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-OFF-01** | FR-OFF-01 | Download `PRACTICE` package vs block `GRADED` | Enrolled student; 1 `PRACTICE` & 1 `GRADED` published assessment | 1. `GET /offline/practice-packages/{practiceId}`.<br>2. `GET /offline/practice-packages/{gradedId}`. | Step 1: `200 OK` with questions, `correctAnswer` & `explanation`.<br>Step 2: `403 OFFLINE_GRADED_DOWNLOAD_FORBIDDEN`. | BE (`OfflineSyncPostgresTest`) + E2E (`03-offline-sync`) — **PASS** |
| **TC-OFF-02** | FR-OFF-02 | Sync offline practice attempts & deduplication | Enrolled student | 1. `POST /offline/sync` with valid `PRACTICE` item (`localAttemptId: L1`, `score: 8`) + 1 `GRADED` item.<br>2. Resend `L1`. | Step 1: `PRACTICE` -> `APPLIED` (stored with `score = NULL`), `GRADED` -> `REJECTED` (`OFFLINE_GRADED_SUBMISSION_FORBIDDEN`).<br>Step 2: `L1` -> `DUPLICATE`. | BE (`OfflineSyncPostgresTest`) + E2E (`03-offline-sync`) — **PASS** |
| **TC-PWA-01** | FR-PWA-01 | Production app shell offline reload | Built frontend served via `vite preview` | Load app online (SW registers & caches shell) -> switch browser offline -> reload page. | App shell renders cleanly without browser network error page; every build chunk is served from the cache; connectivity banner reflects offline state. | FE PWA (`05-pwa-shell.spec.ts`) — **PASS (Prod Build)** |
| **TC-PWA-02** | FR-PWA-01 | Offline practice flow & reconnect sync in browser | Learner on `/learn/:courseId/assessments` | Save practice offline -> go offline -> open `/offline/practice/:id` -> answer -> reconnect. | Practice loads from IndexedDB while offline; queued result syncs automatically upon reconnection. | FE UI (`04-assessment-ui.spec.ts`) — **PASS (Mocked API)** |
| **TC-PWA-03** | FR-PWA-01 | Real-backend offline TEXT lesson + multi-account isolation + install prompt | Deployed HTTPS build with 2 accounts | 1. Install PWA.<br>2. Account A caches text lesson, studies offline, reconnects.<br>3. Log out, log in as Account B offline. | Lesson opens offline, syncs once to PostgreSQL; Account B cannot view or sync Account A's cached lesson/queue. | **PENDING (Deployed / Manual)** |

---

### 2.6 Interaction & Notifications (`interaction` — Backend Only)

| TC-ID | Req | Scenario | Preconditions | Steps | Expected Result | Layer & Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-INT-01** | FR-INT-01 | Lesson discussion post, reply, edit & moderation | Enrolled learner & TA (`discussion:moderate`) | Learner posts root comment -> replies -> edits -> TA deletes root comment. | Reply creates `COMMENT_REPLY` notification; edit sets `edited=true`; TA soft-deletes root + replies (`REMOVED`) and notifies author (`COMMENT_REMOVED`). | BE (`DiscussionService` tests) — **PASS** |
| **TC-INT-02** | FR-INT-02 | Report comment & duplicate open-report prevention | Visible comment by Learner A; Learner B | Learner B reports comment twice while still `OPEN`; Learner A attempts to report own comment. | First report: `201 OPEN`. Second report: `409 ALREADY_REPORTED`. Own report: `400 CANNOT_REPORT_OWN_COMMENT`. | BE (`ContentReportConcurrencyPostgresTest`) — **PASS** |
| **TC-INT-03** | FR-INT-03, 04 | Announcements, deadline reminders & notification preferences | Course owner; Learner with `courseAnnouncements: false` | 1. Owner posts announcement.<br>2. Owner schedules deadline within 24h; run scheduled scan twice. | Opted-out learner receives no announcement notification; deadline reminders delivered at-most-once via `SKIP LOCKED` + partial unique index. | BE (`interaction` Postgres tests) — **PASS** |

---

### 2.7 Administration & Audit (`admin`)

| TC-ID | Req | Scenario | Preconditions | Steps | Expected Result | Layer & Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-ADM-01** | FR-ADM-01 | Lock/unlock user & self/admin protection | `ADMIN` and regular `USER` | 1. Lock `USER` (`PATCH /admin/users/{id}/status`).<br>2. Attempt to lock self or another `ADMIN`. | Step 1: `200 LOCKED`, tokens revoked, audit entry + `AccountStatusChanged` event created.<br>Step 2: `409 CANNOT_LOCK_SELF` / `CANNOT_LOCK_ADMIN`. | BE + E2E (`01-happy-path`) — **PASS** |
| **TC-ADM-02** | FR-ADM-02 | Hide published course & block owner self-restore | `PUBLISHED` course | 1. Admin hides course.<br>2. Owner attempts to re-publish.<br>3. Admin restores course. | Step 1: `HIDDEN`, `hiddenByAdmin=true`, audit logged.<br>Step 2: `409 COURSE_HIDDEN_BY_ADMIN`.<br>Step 3: `PUBLISHED`, flag cleared. | BE (`CourseModerationService` tests) — **PASS** |
| **TC-ADM-03** | FR-ADM-03 | Concurrent report resolution | `OPEN` content report; 2 Admins | Two concurrent `POST /admin/reports/{id}/resolution` requests. | Exactly one commits (`200 RESOLVED`/`DISMISSED`) with 1 audit entry; loser receives `409 REPORT_ALREADY_RESOLVED`. | BE (`ContentReportConcurrencyPostgresTest`) — **PASS** |

---

### 2.8 Accessibility (`accessibility` + Frontend)

| TC-ID | Req | Scenario | Preconditions | Steps | Expected Result | Layer & Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **TC-A11Y-01** | FR-A11Y-01 | Concurrent preferences read/upsert & revision conflict | New authenticated user | 1. Concurrent `GET /me/preferences`.<br>2. `PUT` with `fontScale: 120, theme: DARK, highContrast: true, expectedRevision: 0`.<br>3. Repeat `PUT` with stale `expectedRevision: 0`.<br>4. `POST /me/preferences/reset`. | Step 1: `200` defaults (`revision: 0`), no 500 race.<br>Step 2: `200` (`revision: 1`).<br>Step 3: `409 PREFERENCES_REVISION_CONFLICT` (`currentRevision: 1`).<br>Step 4: reset to defaults (`revision: 2`). | BE (`PreferencePostgresTest`) + E2E (`04-a11y-responsive`) — **PASS** |
| **TC-A11Y-02** | FR-A11Y-02 | Keyboard-only navigation, responsive viewports & 200% zoom | Running frontend | Run `04-a11y-responsive.spec.ts` on the public auth and catalogue pages and `/admin` across mobile/desktop viewports and 200% text scale. | Controls reachable via `Tab`/`Enter`, semantic labels & main landmark present, no horizontal layout breakage. | FE E2E (`04-a11y-responsive`) — **PASS** |
| **TC-A11Y-03** | FR-A11Y-02 | Screen reader & fresh Lighthouse audit on deployed build | Deployed HTTPS build | Run NVDA/VoiceOver walkthrough + fresh Lighthouse Accessibility/PWA audit on production URL. | Screen reader announces roles/errors accurately; Lighthouse Accessibility score recorded. | **PENDING (Deployed / Manual)** |

---

## 3. Reproducibility Commands

```powershell
# 1. Full Backend Suite (unit + Modulith + RBAC matrix + PostgreSQL 17 integration tests)
# Requires DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET pointing to a throwaway PostgreSQL DB
.\mvnw.cmd clean test

# 2. Frontend Static Checks & Production Build
cd frontend
npm run lint
npm run build

# 3. Frontend Automated Browser Suites
npm run test:ui    # 04-assessment-ui, 06-offline-session, 07-community, 08-teaching (mocked API)
npm run test:pwa   # 05-pwa-shell.spec.ts (production build)

# 4. Core Full-Stack E2E (requires backend on :8080, frontend on :5173, throwaway ADMIN credentials)
npx playwright test e2e/01-happy-path.spec.ts e2e/02-authz-negative.spec.ts e2e/03-offline-sync.spec.ts e2e/04-a11y-responsive.spec.ts
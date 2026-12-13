# LearnAnywhere — final report draft

**CO3103, Software Engineering, Semester 261.** Source baseline: local `feat/fix-backend` working tree inspected 12 December 2026, with substantial uncommitted changes (HEAD to be recorded at release). This is an **English report draft**, not a submission-ready PDF. Claims about deployment, people and performance must be completed from verifiable team evidence before submission.

## 1. Problem, users and scope

LearnAnywhere is a web platform for learners to find and study courses, course owners to author content, and platform administrators to moderate users, courses, categories and reports. A regular active account becomes a course owner by creating a course; `ADMIN` is a platform role. Course team membership adds per-course responsibilities, including grading permission. This model supports the proposal's learner/instructor/administrator personas without a global `INSTRUCTOR` role.

The implemented backend covers account lifecycle, public catalogue, course authoring, enrolment and progress, assessment, offline progress/practice APIs, interaction, administration and accessibility preferences. The checked-out browser covers catalogue, account (including display/accessibility settings), authoring, learning/player, assessment (attempt, result, grading, instructor list/editor), offline practice and administrative pages, with a PWA manifest and service worker. There is no browser UI for discussion, announcements, deadline reminders or notifications (backend only). The product is not yet proven to satisfy every required user workflow in a live demo on a deployed build.

## 2. Requirements traceability

| Requirement from project brief | Design/implementation evidence | Verification status and limit |
|---|---|---|
| Accounts and role protection | `user`, Spring Security JWT, RBAC authorities, `AccountStateFilter`, `/auth/*` | Full backend suite passed on PostgreSQL (section 5); Playwright `02-authz-negative` passed. Schema: [user](../data-model/user-data-model.md), [rbac](../data-model/rbac-data-model.md); API: [API reference](../api/API_REFERENCE.md). |
| Search, details, chapters and two material types | `course` catalogue/authoring controllers, `VIDEO`, `TEXT`, `DOCUMENT`, `SLIDES` lesson types | Playwright core specs passed (12 Dec 2026); [course data model](../data-model/course-data-model.md); use cases in `docs/use-cases/course-content-use-cases.md`. |
| Enrol, study, resume and progress | `learning` controllers and `/learn/:courseId` player | Playwright `01-happy-path` (enrol, study, assessment, grade) passed against the rebuilt backend; [learning data model](../data-model/learning-data-model.md); `docs/use-cases/learning-use-cases.md`. |
| Assessment authoring, attempts, grading/results | `assessment` controllers, PRACTICE/GRADED modes, automatic multiple-choice scoring and essay grading | Backend tests and browser routes present (`/learn/:courseId/assessments`, `/attempts/:attemptId`, `/instructor/assessments/:assessmentId`, grading). `04-assessment-ui.spec.ts` passed with a mocked API; the real-backend path is covered by `01-happy-path` step 1C. See [assessment data model](../data-model/assessment-data-model.md), KI-FINAL-11 to KI-FINAL-13, KI-FINAL-16. |
| Discussion, notifications and content reports | `interaction` controllers and events from `learning`/`admin` | Backend source/tests present ([interaction data model](../data-model/interaction-data-model.md), `docs/use-cases/interaction-use-cases.md`). **No browser UI** for discussion, announcements, reminders or notifications. |
| Moderation, dashboard and audit | `admin` controllers plus `course` category ADMIN listing | Admin pages and backend tests present; Playwright `01` step 1B loads `/admin/users`. See [admin data model](../data-model/admin-data-model.md), `docs/use-cases/administration-use-cases.md`, KI-FINAL-14, KI-FINAL-15, KI-FINAL-18. |
| Hướng 7: installable PWA, offline lessons/queue/sync, accessibility | `learning/sync`, `offline` practice APIs, `accessibility` preferences; React semantic controls | Backend sync/practice APIs, preferences, web manifest, service worker, IndexedDB lesson/practice storage and queues exist. Partially evidenced; see advanced evaluation, KI-FINAL-02, KI-FINAL-17 and [accessibility](../data-model/accessibility-data-model.md)/[offline](../data-model/offline-data-model.md) data models. |
| Deployment and reproduction | Dockerfiles, `docker-compose.prod.yml`, Flyway V1–V22, installation guide | Docker images were never built or run here; deployment URL/access not verified. Flyway applied V18–V22 to an existing demo database (12 Dec 2026). See KI-FINAL-05. |

The 92-endpoint reference is [docs/api/API_REFERENCE.md](../api/API_REFERENCE.md); the route list and module relationships are in [Architecture and API](ARCHITECTURE_AND_API.md). The initial SRS and this project brief are requirement sources; this table deliberately distinguishes implemented code from demonstrated behavior.

## 3. Architecture, data and technical decisions

The system is a modular monolith: one Spring Boot 4.1.2 application on Java 25, eight domain modules, REST/JSON controllers, Spring Security, Spring Data JPA, PostgreSQL 17 and Flyway. React 19/TypeScript/Vite 8 provides the browser application. Server-side authorization enforces platform permissions, ownership, team membership and enrolment. `@Version` protects selected mutable records; course metadata updates carry `expectedVersion`. Course content is editable in DRAFT and locked after publication to preserve learner progress. Categories are retained and switched between PUBLIC and PRIVATE instead of deleted; existing course associations remain intact.

The API publishes domain events for completed learning and administrative changes. Interaction listeners produce in-app notifications after commit. Event replay and deduplication need operational monitoring; the event registry table is created by migration V7. Direct module APIs are used when a request needs a synchronous answer. This reduces cross-module repository access while keeping deployment simple. The cost is that all modules scale and deploy together.

The data model spans users and tokens, category/course/section/lesson/team, enrolments and lesson progress, assessments/questions/attempts/answers, discussion/reports/notifications and audit records. Migrations V1–V22 are the reproducible schema source. See the [current schema summary](DATA_MODEL.md), the per-module files under `docs/data-model/` and the migration files; the ERD image must be checked against V22 before inclusion in a final PDF (Unverified).

## 4. Advanced component: Hướng 7

The backend implements operation receipts for learning sync, furthest-position semantics, completion preservation, and PRACTICE-only offline assessment package/sync restrictions. It also stores accessibility preferences. The proposal calls for an installable PWA, locally stored lessons, an offline operation queue, reconnection conflict handling and accessibility checks in the **integrated product**. The frontend now adds a manifest, a production service worker (app shell), account-scoped IndexedDB storage for lessons and PRACTICE packages, and progress/practice queues. The evaluation protocol, missing baseline/result cells and demo scenario are documented in [Advanced evaluation](ADVANCED_EVALUATION.md). Offline browser tests passed on 12 December 2026 (mocked API for practice/reconnect; production build for shell reload); a real-backend offline lesson run is not recorded.

## 5. Testing, security and quality

On 12 December 2026, on a local machine with a throwaway PostgreSQL 17 database, the full backend suite `mvnw clean test` with the DB variables set finished with **1,244 tests, 0 failures, 0 errors, 0 skipped** (BUILD SUCCESS). Playwright against the rebuilt backend: core specs 01-04 **11 passed**; `04-assessment-ui.spec.ts` (`playwright.ui.config.ts`) **3 passed** after a one-line fix that preloads the offline practice route chunk; `05-pwa-shell.spec.ts` (`playwright.pwa.config.ts`, production build) **1 passed**. Frontend `eslint`, `tsc -b` and `vite build` were clean, and Flyway applied V18–V22 to an existing demo database. An earlier run without database variables (1,043 tests, 203 skipped) is historical and not the current evidence. Lighthouse figures older than 12 December 2026 are not re-measured (Unverified).

Security controls in source include JWT verification, account-state checks, RBAC, password hashing and rate limiting. CORS takes an environment value; the production bundle requires a browser-reachable API base URL. `README.md` no longer publishes example values that look like live credentials. CI currently runs Maven verification with PostgreSQL on PR/push to `main`; it does not run the frontend build or browser E2E. Older QA figures in the repository describe an earlier checkout and must not be represented as results for this branch. Details are in [the test report](../qa/TEST_REPORT.md) (verify it matches the figures above) and open issues in [KNOWN_ISSUES.md](../qa/KNOWN_ISSUES.md).

## 6. Deployment, limits and project reflection

The repository contains backend/frontend Dockerfiles and a three-service Compose configuration with a PostgreSQL health check. The setup guide documents environment variables and a course/learner/admin demo sequence. Production HTTPS, public URL, demo credentials and demo video are **not supplied or verified**. A manual seed script exists in `scripts/seed-demo/README.md` (it targets a disposable database).

The main delivery risk is presentation overclaim: API-driven Playwright tests and mocked-API browser tests do not replace a deployed, real-backend run. Open limits are tracked as KI-FINAL-01 to KI-FINAL-18 in [KNOWN_ISSUES.md](../qa/KNOWN_ISSUES.md), notably: no browser UI for interaction features, no frontend CI (KI-FINAL-04), no real email delivery (KI-FINAL-09), URL-only lesson media (KI-FINAL-10), in-memory rate limits (KI-FINAL-08), and deployment not verified (KI-FINAL-05). The next priority is live deployment verification. The team should attach issue/PR/commit evidence for each member's contribution and record deviations from the original proposal. Individual contributions, lessons learned and future work require the team's factual input; they must not be invented from source code.

## References and appendices to attach

- Course brief: `proposal_VI.pdf`, sections 4–8 and final-report rubric sections 12.4–12.5.
- Repository release commit/tag, issue and PR links, weekly progress Google Doc.
- Current architecture/API map, ERD checked against V22, test evidence, advanced-component evaluation, screenshots/video, deployment URL and slides.

**Submission gate:** produce an English PDF from a reviewed final report, verify every link and account from outside the developer machine, and fill the team-owned fields in [the submission checklist](SUBMISSION_CHECKLIST.md). The brief states the final-report main-content page limit is not specified; it still requires concise, evidence-backed content.

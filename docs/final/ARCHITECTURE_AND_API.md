# Current-source architecture and API inventory

**Snapshot:** local `feat/fix-backend` working tree, 12 December 2026; module, endpoint, migration and browser references updated against branch `chore/readme-and-fixes` on 23 December 2026. This file describes source routes, not a deployed release. The controllers are the authority for route presence; runtime behavior still needs database-backed checks.

## System structure

```mermaid
flowchart LR
  Browser[React SPA / Vite build] -->|JSON over HTTPS in deployment| Security[Spring Security: JWT, account state, RBAC]
  Security --> Controllers[Spring MVC controllers]
  Controllers --> Modules[Spring Modulith business modules]
  Modules --> JPA[Spring Data JPA]
  JPA --> PG[(PostgreSQL 17)]
  Flyway[Flyway V1-V25] --> PG
  Learning[learning] -->|CourseApi direct query| Course[course]
  Assessment[assessment] -->|Course/Learning public APIs| Course
  Admin[admin] -->|CourseApi direct query| Course
  Learning -->|CourseCompleted event| Interaction[interaction]
  Admin -->|CourseHiddenByAdmin / AccountStatusChanged events| Interaction
```

This is a **modular monolith**: one deployable Spring Boot process, with modules separated by Java packages and checked by `ModularityTests`. A direct module API answers synchronous questions; Spring Modulith events announce committed changes to notification listeners. `@ApplicationModuleListener` processes these events asynchronously in a separate transaction. `application.yaml` enables republication of outstanding events on restart, so delivery is at-least-once and a listener can run more than once for the same event. The notification listeners in `interaction` are written to tolerate this; the audit listener in `admin` is not yet idempotent and can write a duplicate audit row after a redelivery (see `docs/qa/KNOWN_ISSUES.md`). This is not a queue or independently deployed microservice system.

## Module ownership

| Module | Main responsibility | Representative tables |
|---|---|---|
| `user` | Registration, login, token lifecycle, profile, password reset, account status | users, roles, refresh and reset tokens |
| `course` | Categories, catalogue, owner authoring, sections, lessons, team and publication | categories, courses, sections, lessons, course team |
| `learning` | Enrolment, study progress, resume and offline operation receipts | enrolments, lesson progress, sync operations |
| `assessment` | Practice/graded assessments, questions, attempts (autosave, grace period, expiry job), grading, results and own attempt history | assessments, questions, attempts, answers |
| `offline` | Practice package download and offline practice result sync | offline submission records/attempt links |
| `interaction` | Discussion, reports, announcements, notifications, notification preferences and deadline reminders | comments, reports, announcements, notifications, notification_preferences |
| `admin` | User/course moderation, report resolution, dashboard and audit log | audit log |
| `accessibility` | Per-account preference API | user preferences |

`shared` contains the cross-cutting HTTP, security (JWT filter chain, rate limiting, account state check) and error handling, the common contracts and the role-based access control. Flyway scripts `V1` through `V25` define the current schema. The backend runs with `ddl-auto: none`; it must not depend on Hibernate silently creating missing tables.

## Module dependencies

The arrows are compile-time dependencies, read from the `import` statements on 23 December 2026. `ModularityTests` fails on a cycle or on access to another module's internals. Every module except `shared` also uses `shared`; those arrows are left out.

```mermaid
flowchart TB
  course --> user
  learning --> course
  assessment --> course
  assessment --> learning
  assessment --> user
  offline --> assessment
  offline --> user
  interaction --> course
  interaction --> learning
  interaction --> user
  interaction --> admin
  admin --> course
  admin --> learning
  accessibility
```

| Module | Public surface other code uses |
|---|---|
| `user` | `UserApi`, `UserSummary` |
| `course` | `CourseApi` and its records; `CourseEnrolmentCheck`, which `learning` implements so that `course` can ask about enrolment without depending on `learning` |
| `learning` | `LearningApi`, `LearningEvents` |
| `assessment` | `AssessmentApi`, `PracticePackageView`, `OfflinePracticeOutcome` |
| `admin` | `AdminEvents` |
| `shared` | security and error handling; `shared.contract.AccountAdministration` (implemented by `user`) and `ContentModeration` (implemented by `interaction`), both used by `admin`; `AuditEvent` |
| `offline`, `interaction`, `accessibility` | HTTP endpoints only |

## Request and event flows

A protected request, for example opening a lesson:

```mermaid
sequenceDiagram
  actor User
  participant FE as React
  participant SEC as Security filters
  participant MVC as StudyController
  participant SVC as StudyService
  participant API as CourseApi
  participant DB as PostgreSQL
  User->>FE: open a lesson
  FE->>SEC: GET /api/v1/learning/courses/{courseId}/lessons/{lessonId} with Bearer JWT
  SEC->>SEC: verify signature, expiry, account state and session version
  SEC->>MVC: authenticated principal (user id)
  MVC->>SVC: openLesson(userId, courseId, lessonId)
  SVC->>API: course and lesson snapshot (ids and records, no entities)
  SVC->>DB: read enrolment and progress
  SVC-->>MVC: LessonViewResponse
  MVC-->>FE: JSON, or Problem Details with a code
```

The browser never decides access: route guards only choose what to show, and the server checks every request. `spring.jpa.open-in-view` is `false`, so a service loads everything the response needs inside its transaction.

Events announce completed actions. They are stored in `event_publication` within the publishing transaction and handled after the commit:

```mermaid
flowchart LR
  L["learning: CourseCompleted"] --> REG[("event_publication")]
  A["admin: CourseHiddenByAdmin, AccountStatusChanged"] --> REG
  C["course: AuditEvent (category actions)"] --> REG
  REG --> I["interaction: InteractionEventListener"]
  REG --> AU["admin: AuditEventListener"]
  I --> N[("notifications")]
  AU --> LOG[("audit_entries")]
```

## HTTP contract map

The source has **93 endpoints**, all under `/api/v1`. The authoritative per-endpoint request/response, access rule, error codes and techniques are in [docs/api/API_REFERENCE.md](../api/API_REFERENCE.md); this table only gives the per-module count and the matching schema document. A valid token is required unless the reference marks the route public. Platform `ADMIN` routes also require administrator authorization. Course ownership, team membership and enrolment are checked in services, not inferred from the frontend route guard. Errors use Problem Details with a machine-readable `code`, including 404, 405 and 415 responses.

| Module | Endpoints | Route families (base path) | Data model |
|---|---|---|---|
| user (auth) | 8 | `/auth`: register, login, refresh, logout, me, change password, forgot/reset password | [user](../data-model/user-data-model.md), [rbac](../data-model/rbac-data-model.md) |
| accessibility | 3 | `/me/preferences`: read, update, reset | [accessibility](../data-model/accessibility-data-model.md) |
| admin | 9 | `/admin/users`, `/admin/courses`, `/admin/reports`, `/admin/dashboard`, `/admin/audit-log` | [admin](../data-model/admin-data-model.md) |
| course | 25 | `/courses`, `/categories`, `/admin/categories`, `/instructor/courses` (courses, team, sections, lessons), `/instructor/assisted-courses` | [course](../data-model/course-data-model.md) |
| learning | 12 | `/learning/courses/{id}/...` (enrolment, outline, lessons, position, complete, resume, progress, learners), `/learning/my-courses`, `/learning/sync` | [learning](../data-model/learning-data-model.md) |
| offline | 2 | `/offline/practice-packages/{id}`, `/offline/sync` | [offline](../data-model/offline-data-model.md) |
| assessment | 17 | `/courses/{id}/assessments`, `/assessments/{id}/...` (authoring, questions, publish, attempts), `/attempts/{id}/...` (answers, submit, grading, grade, result), `/me/attempts` | [assessment](../data-model/assessment-data-model.md) |
| interaction | 17 | `/lessons/{id}/discussion`, `/comments/{id}`, announcements, deadline-reminders (create, list, update, delete), `/notifications`, `/notification-preferences` | [interaction](../data-model/interaction-data-model.md) |

Notable current behavior: there is **no category DELETE endpoint** (categories switch PUBLIC/PRIVATE); `COURSE_NOT_AVAILABLE` is returned for unpublished courses; assessment authoring supports edit and delete while the assessment is DRAFT; `POST /assessments/{id}/attempts` returns 201 for a new attempt and 200 when resuming; change-password has a per-user rate limit. Known open limits are listed in [KNOWN_ISSUES.md](../qa/KNOWN_ISSUES.md) (KI-FINAL-01 to KI-FINAL-27).

## Browser coverage and gap

`frontend/src/router.tsx` mounts these routes. Public: `/`, `/courses`, `/courses/:slug`, `/explore` (redirect) and `/auth/login`, `/auth/register`, `/auth/forgot-password`, `/auth/reset-password`. Authenticated: `/account` (profile, password, display/accessibility settings), `/learn` and `/learn/:courseId` (player), `/learn/:courseId/assessments`, `/attempts/:attemptId` and `/attempts/:attemptId/result`, `/offline/practice/:assessmentId`, `/notifications`, `/notifications/settings`, `/courses/:courseId/announcements` (the course team manages announcements and deadline reminders in tabs of the course editor), `/courses/:courseId/lessons/:lessonId/discussion`, and instructor routes `/instructor`, `/instructor/courses/new`, `/instructor/courses/:id`, `/instructor/courses/:courseId/assessments`, `/instructor/assessments/:assessmentId` (editor) `/instructor/courses/:courseId/assessments/:assessmentId/grading` (submissions queue), `/instructor/attempts/:attemptId/grade`, `/instructor/assisted` and `/instructor/assisted/:courseId` (teaching assistant); learners also have `/results` (own attempts). Administrator only: `/admin/users`, `/admin/courses`, `/admin/categories`, `/admin/reports`, `/admin/audit-log`. Unknown paths render a not-found page.

PWA pieces in `frontend/`: `public/manifest.webmanifest`, `public/sw.js` (app-shell cache, registered only in production builds), a connectivity banner, and `src/services/offlineLearning.ts` (IndexedDB, account-scoped lesson/practice storage plus progress and practice queues). Verified on 12 December 2026 against a rebuilt backend and throwaway PostgreSQL 17: core Playwright specs 01-04 (11 passed), `04-assessment-ui.spec.ts` (3 passed, mocked API) and `05-pwa-shell.spec.ts` (1 passed, production build). The discussion, announcement and notification pages were added later with mocked-API specs (`06-offline-session.spec.ts`, `07-community.spec.ts`), which are not part of that run. Remaining gaps: install-prompt evidence and a real-backend offline lesson run are not recorded; see KI-FINAL-01 and KI-FINAL-02.

## Deployment view (Docker Compose)

The repository provides a single-host three-container setup (`docker-compose.prod.yml`). Public TLS/HTTPS termination is handled externally by a reverse proxy in front of the host ports.

```mermaid
flowchart TB
  subgraph Client["User Device (Browser / Installed PWA)"]
    SPA["React 19 SPA (Vite 8 bundle)"]
    SW["Service Worker (sw.js)<br/>App-shell Cache"]
    IDB[("IndexedDB<br/>Account-scoped lessons, practice & queues")]
    SPA <--> SW
    SPA <--> IDB
  end

  subgraph Host["Production Host (Docker Compose)"]
    Proxy["Reverse Proxy / TLS (External HTTPS)"]
    FE["Frontend Container (Nginx :80)<br/>Static SPA + manifest.webmanifest"]
    BE["Backend Container (Temurin JRE 25 :8080)<br/>Spring Boot 4.1.2 Modular Monolith<br/>Flyway V1–V25 (ddl-auto: none)"]
    DB[("PostgreSQL 17 Container<br/>Internal network only")]

    Proxy --> FE
    Proxy --> BE
    BE --> DB
  end

  SPA -->|"HTTPS (Static assets)"| Proxy
  SPA -->|"HTTPS /api/v1/* (JSON + Bearer JWT)"| Proxy

```

| Artefact | Built by and placed in | Note |
|---|---|---|
| Frontend `dist` | Node 22 build stage, served by the Nginx image | `VITE_API_BASE_URL` is compiled in, so it must be reachable from the browser |
| Backend JAR | Temurin 25 JDK build stage, Temurin 25 JRE runtime image | one container for all modules, runs as a non-root user |
| Flyway scripts | inside the JAR, applied at start-up | Hibernate never creates the schema |
| Database files | `pgdata` volume | the database port is not published by `docker-compose.prod.yml` |
| Secrets and origins | environment of the backend container | never part of the frontend bundle |
| Service worker, IndexedDB | the user's device | external media is not cached by the application |

The repository does not define a load balancer, a TLS proxy, a CDN, a managed database or an orchestrator; the reverse proxy in the diagram has to be provided by whoever deploys it. CI (`.github/workflows/ci.yaml`) runs Maven `verify` against a disposable PostgreSQL service and deploys nothing.

## PWA & Offline Synchronization Architecture (Direction 7)
Offline capabilities are scoped to the authenticated account inside IndexedDB (`frontend/src/services/offlineLearning.ts`) and strictly guard against unauthorized offline graded exams.

```mermaid
flowchart LR
subgraph Online["1. Online Preparation"]
L1["Save Text Lessons Offline"] --> IDB_L[("IndexedDB: Cached Lessons")]
L2["GET /api/v1/offline/practice-packages/{id}<br/>(PRACTICE only; GRADED -> 403)"] --> IDB_P[("IndexedDB: Practice Packages")]
end

subgraph Offline["2. Offline Execution (sw.js serves app shell)"]
IDB_L --> Study["Study Lesson & Track Position"]
Study --> Q_Prog[("Progress Queue<br/>operationId (UUID), recordedAt")]
IDB_P --> Quiz["Self-Grade Practice Quiz"]
Quiz --> Q_Prac[("Practice Queue<br/>localAttemptId (UUID), timestamps")]
end

subgraph Reconnect["3. Reconnection Sync (Idempotent)"]
Q_Prog -->|"POST /api/v1/learning/sync<br/>(<=100 ops, sorted by recordedAt)"| S_Learn["Learning Sync Service<br/>Furthest-wins + SHA-256 digest<br/>PK: (user_id, operation_id)"]
Q_Prac -->|"POST /api/v1/offline/sync<br/>(<=100 items)"| S_Off["Offline Guard Service<br/>Dedup: (student_id, local_attempt_id)<br/>Score stored as NULL"]
end
```
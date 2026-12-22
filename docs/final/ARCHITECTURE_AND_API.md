# Current-source architecture and API inventory

**Snapshot:** local `feat/fix-backend` working tree, 12 December 2026; migration and known-issue references updated against branch `chore/readme-and-fixes` on 22 December 2026. This file describes source routes, not a deployed release. The controllers are the authority for route presence; runtime behavior still needs database-backed checks.

## System structure

```mermaid
flowchart LR
  Browser[React SPA / Vite build] -->|JSON over HTTPS in deployment| Security[Spring Security: JWT, account state, RBAC]
  Security --> Controllers[Spring MVC controllers]
  Controllers --> Modules[Spring Modulith business modules]
  Modules --> JPA[Spring Data JPA]
  JPA --> PG[(PostgreSQL 17)]
  Flyway[Flyway V1-V23] --> PG
  Learning[learning] -->|CourseApi direct query| Course[course]
  Assessment[assessment] -->|Course/Learning public APIs| Course
  Admin[admin] -->|CourseApi and UserApi| Course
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
| `assessment` | Practice/graded assessments, questions, attempts (autosave, grace period, expiry job), grading and result publication | assessments, questions, attempts, answers |
| `offline` | Practice package download and offline practice result sync | offline submission records/attempt links |
| `interaction` | Discussion, reports, announcements, notifications, notification preferences and deadline reminders | comments, reports, announcements, notifications, notification_preferences |
| `admin` | User/course moderation, report resolution, dashboard and audit log | audit log |
| `accessibility` | Per-account preference API | user preferences |

`pkg` contains cross-cutting HTTP/security infrastructure; `shared` contains common contracts and RBAC. Flyway scripts `V1` through `V23` define the current schema. The backend runs with `ddl-auto: none`; it must not depend on Hibernate silently creating missing tables.

## HTTP contract map

The source has **91 endpoints**, all under `/api/v1`. The authoritative per-endpoint request/response, access rule, error codes and techniques are in [docs/api/API_REFERENCE.md](../api/API_REFERENCE.md); this table only gives the per-module count and the matching schema document. A valid token is required unless the reference marks the route public. Platform `ADMIN` routes also require administrator authorization. Course ownership, team membership and enrolment are checked in services, not inferred from the frontend route guard. Errors use Problem Details with a machine-readable `code`, including 404, 405 and 415 responses.

| Module | Endpoints | Route families (base path) | Data model |
|---|---|---|---|
| user (auth) | 8 | `/auth`: register, login, refresh, logout, me, change password, forgot/reset password | [user](../data-model/user-data-model.md), [rbac](../data-model/rbac-data-model.md) |
| accessibility | 3 | `/me/preferences`: read, update, reset | [accessibility](../data-model/accessibility-data-model.md) |
| admin | 9 | `/admin/users`, `/admin/courses`, `/admin/reports`, `/admin/dashboard`, `/admin/audit-log` | [admin](../data-model/admin-data-model.md) |
| course | 24 | `/courses`, `/categories`, `/admin/categories`, `/instructor/courses` (courses, team, sections, lessons) | [course](../data-model/course-data-model.md) |
| learning | 12 | `/learning/courses/{id}/...` (enrolment, outline, lessons, position, complete, resume, progress, learners), `/learning/my-courses`, `/learning/sync` | [learning](../data-model/learning-data-model.md) |
| offline | 2 | `/offline/practice-packages/{id}`, `/offline/sync` | [offline](../data-model/offline-data-model.md) |
| assessment | 16 | `/courses/{id}/assessments`, `/assessments/{id}/...` (authoring, questions, publish, attempts), `/attempts/{id}/...` (answers, submit, grading, grade, result) | [assessment](../data-model/assessment-data-model.md) |
| interaction | 17 | `/lessons/{id}/discussion`, `/comments/{id}`, announcements, deadline-reminders (create, list, update, delete), `/notifications`, `/notification-preferences` | [interaction](../data-model/interaction-data-model.md) |

Notable current behavior: there is **no category DELETE endpoint** (categories switch PUBLIC/PRIVATE); `COURSE_NOT_AVAILABLE` is returned for unpublished courses; assessment authoring supports edit and delete while the assessment is DRAFT; `POST /assessments/{id}/attempts` returns 201 for a new attempt and 200 when resuming; change-password has a per-user rate limit. Known open limits are listed in [KNOWN_ISSUES.md](../qa/KNOWN_ISSUES.md) (KI-FINAL-01 to KI-FINAL-20).

## Browser coverage and gap

`frontend/src/router.tsx` mounts these routes. Public: `/`, `/courses`, `/courses/:slug`, `/explore` (redirect) and `/auth/login`, `/auth/register`, `/auth/forgot-password`, `/auth/reset-password`. Authenticated: `/account` (profile, password, display/accessibility settings), `/learn` and `/learn/:courseId` (player), `/learn/:courseId/assessments`, `/attempts/:attemptId` and `/attempts/:attemptId/result`, `/offline/practice/:assessmentId`, and instructor routes `/instructor`, `/instructor/courses/new`, `/instructor/courses/:id`, `/instructor/courses/:courseId/assessments`, `/instructor/assessments/:assessmentId` (editor) and `/instructor/attempts/:attemptId/grade`. Administrator only: `/admin/users`, `/admin/courses`, `/admin/categories`, `/admin/reports`, `/admin/audit-log`. Unknown paths render a not-found page.

PWA pieces in `frontend/`: `public/manifest.webmanifest`, `public/sw.js` (app-shell cache, registered only in production builds), a connectivity banner, and `src/services/offlineLearning.ts` (IndexedDB, account-scoped lesson/practice storage plus progress and practice queues). Verified on 12 December 2026 against a rebuilt backend and throwaway PostgreSQL 17: core Playwright specs 01-04 (11 passed), `04-assessment-ui.spec.ts` (3 passed, mocked API) and `05-pwa-shell.spec.ts` (1 passed, production build). Remaining gaps: a search of `frontend/src` found no browser UI for discussion, announcements, deadline reminders, notifications or notification preferences (these exist only as backend endpoints); install-prompt evidence and a real-backend offline lesson run are not recorded; see KI-FINAL-01 and KI-FINAL-02.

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
    BE["Backend Container (Temurin JRE 25 :8080)<br/>Spring Boot 4.1.2 Modular Monolith<br/>Flyway V1–V23 (ddl-auto: none)"]
    DB[("PostgreSQL 17 Container<br/>Internal network only")]

    Proxy --> FE
    Proxy --> BE
    BE --> DB
  end

  SPA -->|"HTTPS (Static assets)"| Proxy
  SPA -->|"HTTPS /api/v1/* (JSON + Bearer JWT)"| Proxy

```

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
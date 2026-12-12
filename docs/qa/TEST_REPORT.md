# Test Report & NFR Benchmark — Online Platform

## Changelog
- **Round 1 (2026-12-05):** Initial integration testing on `feat/docs-qa-testing` (identified `KI-01`–`KI-11`; E2E reached `10/11 PASS` after initial hotfixes, with `1B` failing due to `KI-03`).
- **Round 2 (2026-12-12):** Re-tested after merging full Frontend & Backend (`V7`–`V17`, `origin/feat/fix-backend` `f0205bb`), fixing `AdminConsole` import & `localAttemptId` in `03-offline-sync.spec.ts` → **Frontend build PASS (`2264` modules in `1.44s`)**, **Playwright E2E `11/11 PASS`**, **Responsive & `200%` Zoom `0px` overflow across all tested routes (`KI-09` fixed)**, **NFR Benchmark `11/11 PASS` (0 errors)**, **Lighthouse Accessibility `100/100`**, and **Backend tests `582/675 PASS` (`0` Failures/Errors, `93` DB integration tests skipped without `DB_URL`)**.

---

## 1. Test Summary by Layer (Round 2 — `2026-12-12`)

| Layer | Command / Tool | Total | Pass | Fail / Error | Skipped | Notes |
|---|---|---:|---:|---:|---:|---|
| Backend Unit & Service Tests | `.\mvnw.cmd test` | 675 | 582 | 0 | 93 | `0` Failures/Errors (`ModularityTests` `KI-04` now PASS); 93 integration tests skipped when `DB_URL` is unset |
| Frontend Production Build | `cd frontend && npm run build` | 1 | 1 | 0 | 0 | `tsc -b && vite build`: `2264` modules in `1.44s`, zero TypeScript/bundler errors |
| Playwright E2E + Offline + A11y | `cd frontend && npx playwright test` | 11 | **11** | **0** | 0 | **11/11 PASS** after aligning with `V7`–`V14` contracts, fixing `KI-03`, and restoring `<Barrier>` (`KI-12`) |
| Chrome Lighthouse (Accessibility) | `npx lighthouse` (`/` & `/auth/login`) | 2 | **2** | **0** | 0 | Both `/` and `/auth/login` scored **`100/100`** (`0` failed audits) after adding `<main>` & `role="alert"` |
| NFR Benchmark & Rate Limit | `node docs/qa/nfr-benchmark.mjs` | 11 | **11** | **0** | 0 | **10/10 APIs 100% 2xx OK** (`p95 <= 132.14 ms`) + `RateLimitFilter` triggers `429` after 5 req/min/IP |

---

## 2. Playwright E2E Details (11/11 PASS)

| Test ID | Scenario | Result | Verification Details |
|---|---|---|---|
| `01-happy-path` (`1A`) | UI Register (`/auth/register`) + UI Login Learner (`/user`) & Admin (`/admin`) | **PASS** | Role-based redirect works; JWT stored in `sessionStorage` |
| `01-happy-path` (`1B`) | UI Admin `/admin/users` loads user table (`UserMgr.tsx`) | **PASS** | `KI-03` fixed (`cast(:pattern as string)` in `UserRepository`); `Users` table renders `EMAIL` column and user rows |
| `01-happy-path` (`1C`) | E2E Course → Publish (`expectedVersion` `V9`) → Enrol → Study 95% → Assessment → Grade → Publish Grades | **PASS** | Full lifecycle passes (`5` MCQ + `4.5` Essay = `9.5` total) with `ddl-auto: none` and Flyway `V1`–`V14` |
| `02-authz-negative` (UI) | `Barrier` blocks Guest from `/user`, `/admin` and blocks `USER` from `/admin` | **PASS** | Caught & fixed `<Barrier>` regression in `router.tsx` (`KI-12`); redirects Guest → `/` and `USER` → `/user` |
| `02-authz-negative` (API) | Cross-role permission matrix (Guest, Admin, Instructor, Learner A/B) | **PASS** | Guest public catalog `GET /courses`, `GET /categories` `200` (`KI-07` fixed), `/auth/me` `401`; non-admin `403`, ownership `403`, `DRAFT` `409`, `ENROLMENT_FORBIDDEN` `403`, `NOT_ENROLLED` `403`, unenrolled attempt `403 ASSESSMENT_FORBIDDEN`, `<90%` `422`, `FORBIDDEN_ATTEMPT` `403`, `MAX_ATTEMPTS_EXCEEDED` `403` |
| `02-authz-negative` (TA) | Teaching Assistant (`canGrade: false/true`, team, enrolment, real essay grading) | **PASS** | Outsider `403`, TA self-elevation `403`, TA self-enrol `403`, TA lists learners `200`, TA with `canGrade=false` blocked from grading (`403 ASSESSMENT_FORBIDDEN`) → granted `canGrade=true` → grades essay (`200 GRADED`) |
| `03-offline-sync` (1) | Learning Sync (furthest-wins, Lost ACK `DUPLICATE`, `V11` `OPERATION_ID_REUSED`, batch > 100) | **PASS** | `200s < 400s` → `IGNORED`, `570s` & `COMPLETE_LESSON` → `APPLIED`, exact retry → `DUPLICATE`, reused `operationId` with different payload (`590s`) → `REJECTED (OPERATION_ID_REUSED)`, `101` ops → `400 SYNC_BATCH_TOO_LARGE` |
| `03-offline-sync` (2) | Offline Assessment Guard (`PRACTICE`, `GRADED`, `LOCKED`) & Token Refresh / Logout | **PASS** | Enrolled learner downloads `PRACTICE` (`200`), syncs with `localAttemptId` (`V13`) → `APPLIED`, Lost ACK retry → `DUPLICATE`; `GRADED` download blocked (`403`) and batch sync returns `200` with `results[0].status = REJECTED (OFFLINE_GRADED_SUBMISSION_FORBIDDEN)`; refresh token & logout clear `sessionStorage` and redirect to `/`; `LOCKED` account rejected by `AccountStateFilter` (`V10`) with `401 TOKEN_REVOKED` |
| `04-a11y-responsive` (1) | Keyboard-only navigation (`Tab` + `Enter`) & semantic audit | **PASS** | Keyboard login & Navbar dropdown via `Enter` work; `<main>`, `<nav>`, and `0` unlabeled buttons on `/user` |
| `04-a11y-responsive` (2) | Responsive (`1280px`, `768px`, `375px`) & `200%` font scaling | **PASS** (`0px` overflow) | `0px` horizontal overflow across all 6 routes & viewports (`KI-09` fixed); 18 refreshed PNGs in `docs/qa/evidence/` |
| `04-a11y-responsive` (3) | Preferences API (`GET`, `PUT` `fontScale=150`/`DARK`/`highContrast`, `reset`) | **PASS** | `200 OK`; `fontScale=200` returns `400` due to DB constraint `80..150` (`KI-10a`) |

---

## 3. Responsive, 200% Font Scaling & Lighthouse Accessibility

Horizontal overflow measured via `document.documentElement.scrollWidth - window.innerWidth` (`> 0px` indicates layout overflow):

| Route | Desktop `1280×720` | Tablet `768×1024` | Mobile `375×812` | `200%` Font (`1280×720`) |
|---|---:|---:|---:|---:|
| `/` (`Home`) | `0px` (OK) | `0px` (OK) | `0px` (OK — fixed `KI-09`) | — |
| `/courses` (Catalog) | `0px` (OK) | `0px` (OK) | `0px` (OK) | — |
| `/auth/login` | `0px` (OK) | `0px` (OK) | `0px` (OK) | `0px` (OK) |
| `/auth/register` | `0px` (OK) | `0px` (OK) | `0px` (OK) | — |
| `/auth/forgot-password` | `0px` (OK) | `0px` (OK) | `0px` (OK) | — |
| `/admin` | — | — | `0px` (OK) | `0px` (OK — fixed `KI-09`) |

Evidence screenshots are stored in `docs/qa/evidence/` (18 refreshed Responsive/200% PNGs + 2 Lighthouse reports: `lighthouse-a11y-home.png`, `lighthouse-a11y-login.png`).

- **Chrome Lighthouse Accessibility (Re-tested `2026-12-12`):**
  - `/` (`http://localhost:5173/`): **`100 / 100`** (`0` failed audits).
  - `/auth/login` (`http://localhost:5173/auth/login`): **`100 / 100`** (`0` failed audits — improved from `97/100` in Round 1 after adding `<main>` and `role="alert"`).

---

## 4. NFR Latency & Rate-Limit Benchmark (`docs/qa/nfr-results.json`)

Measured against `http://localhost:8080` on **`2026-12-12`** (`Windows + Docker PostgreSQL 17.12 + Spring Boot 4.1.2 / Java 27`):

| Endpoint | Samples | OK | Errors | Min (ms) | Avg (ms) | p50 (ms) | p95 (ms) | Max (ms) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `POST /api/v1/auth/login` (BCrypt + JWT) | 4 | 4 | 0 | 79.23 | 93.06 | 80.33 | 132.14 | 132.14 |
| `GET /api/v1/auth/me` | 30 | 30 | 0 | 5.41 | 8.59 | 7.24 | 16.86 | 19.73 |
| `GET /api/v1/me/preferences` | 30 | 30 | 0 | 6.47 | 11.41 | 9.70 | 20.06 | 26.88 |
| `PUT /api/v1/me/preferences` | 20 | 20 | 0 | 8.78 | 14.29 | 11.01 | 26.88 | 39.52 |
| `GET /api/v1/categories` | 20 | 20 | 0 | 6.30 | 8.44 | 7.96 | 11.92 | 12.03 |
| `GET /api/v1/admin/dashboard` | 20 | 20 | 0 | 54.63 | 75.22 | 66.91 | 102.40 | 161.80 |
| `GET /api/v1/admin/users?q=quynhan&status=ACTIVE` | 20 | 20 | 0 | 6.56 | 7.50 | 7.28 | 8.36 | 8.46 |
| `GET /api/v1/offline/practice-packages/{id}` | 20 | 20 | 0 | 10.51 | 13.63 | 12.21 | 21.32 | 22.20 |
| `POST /api/v1/offline/sync` (practice attempt) | 15 | 15 | 0 | 14.32 | 26.96 | 22.98 | 60.90 | 60.90 |
| `GET /api/v1/courses` (public catalog) | 20 | 20 | 0 | 4.72 | 6.81 | 6.50 | 7.86 | 10.87 |

- **Security Rate Limit Check (`RateLimitFilter`):** 6 consecutive invalid `POST /api/v1/auth/login` requests within `< 5s` returned `[401, 429, 429, 429, 429, 429]` → brute-force protection enforced (`CAPACITY = 5` req/min/IP).

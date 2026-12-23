# Installation, reproduction and demo guide

**Source baseline:** branch `chore/readme-and-fixes`, December 2026 (Flyway V1–V25). Verified on 23 December 2026 against a real backend on a fresh PostgreSQL 17 database: backend `clean verify` 1,327 tests with 0 failures, errors or skips; core specs 01-04 11/11; PWA spec 2/2; mocked-API UI specs 21/21; HTTP spot checks 51/51 (see the [test report](../qa/TEST_REPORT.md)). **Not verified:** upgrading a database that already holds data to V25, building and running the Docker images, the password reset flow end to end and deadline reminders end to end. Confirm the final release commit and update this guide before handing it to an evaluator.

## Prerequisites and configuration

Use JDK 25, Node.js supported by Vite 8, npm, PostgreSQL 17, and optionally Docker Compose. The backend reads `.env` as an optional properties file from its working directory. Copy `.env.example` to `.env`, set the `DB_*` values and a newly generated Base64 `JWT_SECRET` of at least 32 random bytes. Keep this file outside Git. The example is a template, not a working secret. The backend uses port 8080; Vite uses 5173. If the browser and API have different origins, set `CORS_ALLOWED_ORIGINS` to the exact frontend origin(s).

### Local database and servers (PowerShell)

Create an empty PostgreSQL database and account with permission to run migrations, then set `DB_URL=jdbc:postgresql://localhost:5432/<database>`, `DB_USERNAME` and `DB_PASSWORD` in `.env`. From the repository root:

```powershell
.\mvnw.cmd spring-boot:run
```

Flyway applies `V1`–`V25` on startup (an existing database is upgraded by applying only the missing versions). `spring.jpa.hibernate.ddl-auto` is `none`; a failed migration must be repaired, not bypassed with schema update. In another terminal:

```powershell
cd frontend
npm ci
Copy-Item .env.example .env.local
npm run dev
```

Open `http://localhost:5173`. The example API address is `http://localhost:8080/api/v1`. `VITE_API_BASE_URL` is embedded at frontend build time and must be browser reachable. CORS also needs the browser's actual origin. Swagger/OpenAPI is disabled by default; set `SPRINGDOC_ENABLED=true` only in a trusted development or staging environment if interactive API documentation is needed.

### Single-host Docker deployment

From the repository root, copy `.env.example` to `.env` and fill the same values. For the included Compose file, `VITE_API_BASE_URL` must point to the backend URL as seen by the evaluator's browser, **not** `db` or `backend` Docker hostnames. Set `CORS_ALLOWED_ORIGINS` to the frontend's public origin. Then:

```powershell
docker compose -f docker-compose.prod.yml --env-file .env up -d --build
docker compose -f docker-compose.prod.yml --env-file .env ps
```

The file exposes the frontend on host port 80 and backend on 8080; it keeps PostgreSQL internal. For public HTTPS, provide TLS and route/proxy configuration separately. No production URL, uptime proof, or cloud account is contained in this repository. Confirm the final deployment from an external device before claiming it is accessible.

## Accounts and sample data

The optional startup admin seed uses `ADMIN_EMAIL`, `ADMIN_USERNAME`, `ADMIN_PASSWORD` only when all three are provided. Put these in the evaluator's secure handover location; do not put actual passwords in this repository or report. A regular user can register through `/auth/register`; an active user may create a course and thereby become its owner. To create demo content: sign in as ADMIN and create a PUBLIC category, sign in as a regular user and create a DRAFT course, add a section and lesson material, then publish; use another account to enrol and study. A manual seed script, `scripts/seed-demo/seed.mjs`, creates three public categories, three published courses with text lessons, four assessments (three PRACTICE, one GRADED) and two fictional accounts (`taylor.nguyen` as course owner, `jordan.lee` as enrolled learner) through the public API. It needs an existing ADMIN account and passwords supplied through environment variables; see `scripts/seed-demo/README.md` for the exact steps. Use it only on a disposable database, keep the passwords out of Git, and verify the result before submission. `seed.mjs` is the supported seed script; `index.mjs` and its helper modules in the same folder are a larger, experimental loader that is not part of the documented procedure.

## Automated checks

```powershell
.\mvnw.cmd test
cd frontend
npm run build
npm run lint
npm run test:ui
npm run test:pwa
```

`test:ui` runs `04-assessment-ui.spec.ts`, `06-offline-session.spec.ts`, `07-community.spec.ts` and `08-teaching.spec.ts` (mocked API, Vite dev server on port 5174). `test:pwa` runs `05-pwa-shell.spec.ts` against the production build served by `vite preview` on port 5176; build first with `npm run build`. There is no `e2e` npm script: the core specs `01-happy-path`, `02-authz-negative`, `03-offline-sync` and `04-a11y-responsive` in `frontend/e2e/` are run with `npx playwright test` and the spec file names (default config, port 5173), with `ADMIN_USERNAME` and `ADMIN_PASSWORD` of a throwaway admin exported in the test process. The form that ran green on 12 December 2026 (backend on port 8080, 11 tests) is `cd frontend; npx playwright test e2e/01-happy-path.spec.ts e2e/02-authz-negative.spec.ts e2e/03-offline-sync.spec.ts e2e/04-a11y-responsive.spec.ts`. The API rate-limits sign-in to five attempts per minute per address, so wait about a minute before running it again.

`04-a11y-responsive` writes screenshots into the tracked folder `docs/qa/evidence/`; review or discard them before committing.

For database integration tests, use a **disposable** PostgreSQL database and export `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and `JWT_SECRET` in the test process. These tests are skipped when the database URL is absent. The CI workflow provisions PostgreSQL and runs `./mvnw verify`; local `mvnw test` without DB variables is a narrower result. The core Playwright specs require Chromium, the API on `http://localhost:8080`, a throwaway admin account and a writable database; they write records. Do not aim it at production or an irreplaceable development database.

## Presentation walk-through

1. Open the public catalogue as a guest, search and filter a published course, and show its detail.
2. Sign in as the course owner; open the instructor editor, show sections and lesson materials, and explain the DRAFT-to-PUBLISHED rule.
3. Sign in as a learner; enrol, open a lesson, save position, complete it, and show the updated progress and resume point.
4. Sign in as ADMIN; show user/course/category moderation, reports and audit entries.
5. Demonstrate the offline practice path: as the learner open an assessment list, save a PRACTICE package for offline use, go offline, answer, reconnect and show the synced result; then show the installable manifest/offline shell on a production build. Routes: `/courses`, `/instructor`, `/instructor/assisted` (teaching assistant), the grading queue `/instructor/courses/{courseId}/assessments/{assessmentId}/grading`, `/results`, `/learn`, `/learn/{courseId}`, `/learn/{courseId}/assessments`, `/offline/practice/{assessmentId}` and `/admin`. To add a teaching assistant by e-mail, type it exactly as registered (the match is case-sensitive).

The 13 December package also needs a production URL, safe demo-account handover, release commit/tag, report PDF, slides, and weekly progress link. These are team-owned items that the repository does not contain.

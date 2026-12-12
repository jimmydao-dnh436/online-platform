# Verification report — current working tree

**Date:** 12 December 2026 (ICT). **Source:** local `feat/fix-backend`, HEAD `ec34b89` plus uncommitted code and UI changes. The previous report's 303-test, 10/11-Playwright and 2026-12-05 performance figures belong to an earlier source state and are **not current results**. No source code was changed for this documentation review.

## Latest verified run (12 December 2026, after the assessment and offline batches)

Run on the local machine against a throwaway PostgreSQL 17 database, on the working tree that contains Flyway V1–V22. This section supersedes the 1,043/203-skipped and 1,047 figures below, which are kept as the history of earlier states.

| Check | Observed result | What it proves |
|---|---|---|
| `mvnw clean test` with DB variables set | **BUILD SUCCESS: 1,244 tests, 0 failures, 0 errors, 0 skipped**; `ModularityTests` passed | The complete Java suite, including PostgreSQL migration, constraint, locking and Modulith checks, passes on a clean database. One earlier run of the same session had one failure in `CourseLearnersRbacPostgresTest`, caused by a stale assertion about the teaching-assistant grants after V21; the test was updated and the full suite re-run. |
| Flyway on an existing demo database | V18–V22 applied on startup | The upgrade path from V17 works on data that already existed. |
| Playwright core specs `01-happy-path`, `02-authz-negative`, `03-offline-sync`, `04-a11y-responsive` against the rebuilt backend | **11 passed** | Learner, authorization-negative, offline sync API and responsive/accessibility flows. |
| `playwright.ui.config.ts` (`04-assessment-ui.spec.ts`, mocked API) | **3 passed** | Online assessment attempt and result, offline practice with reconnect sync, display settings. A first run failed because the offline practice route chunk was not preloaded; a one-line preload fix was applied and the test passed. |
| `playwright.pwa.config.ts` (`05-pwa-shell.spec.ts`, production build) | **1 passed** | The installed shell opens after network loss. |
| `frontend` eslint, `tsc -b`, `vite build` | Clean | Static checks and production bundle build. |
| `node docs/qa/nfr-benchmark.mjs` against rebuilt `V1`–`V22` backend (`2026-12-12T16:36Z`) | **10/10 APIs 100% 2xx OK** + Rate Limit `429` triggered | Verifies API latency (`p50 <= 42.98 ms` for all non-BCrypt endpoints) and brute-force rate limiting (`[401, 401, 401, 429, 429, 429]`) on the final `V22` schema. See table below & `docs/qa/nfr-results.json`. |
| Chrome Lighthouse Accessibility (`/` & `/auth/login`, `2026-12-12`) | **`100/100`** on both `/` and `/auth/login` (`0` failed audits) | Confirms WCAG landmark/label/alert fixes on core entry pages. |

### NFR Latency & Rate-Limit Benchmark (`docs/qa/nfr-results.json`, `2026-12-12T16:36Z`)

Measured on `localhost` (`Windows + Docker PostgreSQL 17.12 + Spring Boot 4.1.2 / Java 27`, Flyway `V1`–`V22`, merged commit `776b589`):

| Endpoint | Samples | OK | Errors | Min (ms) | Avg (ms) | p50 (ms) | p95 (ms) | Max (ms) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `POST /api/v1/auth/login` (BCrypt + JWT, incl. cold start) | 4 | 4 | 0 | 147.99 | 290.93 | 148.36 | 701.88 | 701.88 |
| `GET /api/v1/auth/me` | 30 | 30 | 0 | 11.83 | 14.91 | 14.91 | 17.25 | 18.74 |
| `GET /api/v1/me/preferences` | 30 | 30 | 0 | 10.91 | 14.29 | 13.69 | 19.57 | 21.66 |
| `PUT /api/v1/me/preferences` | 20 | 20 | 0 | 10.46 | 23.48 | 20.44 | 29.66 | 91.55 |
| `GET /api/v1/categories` | 20 | 20 | 0 | 11.07 | 14.24 | 13.66 | 17.65 | 25.97 |
| `GET /api/v1/admin/dashboard` | 20 | 20 | 0 | 34.93 | 48.86 | 42.98 | 104.38 | 113.50 |
| `GET /api/v1/admin/users?q=quynhan&status=ACTIVE` | 20 | 20 | 0 | 12.28 | 17.47 | 14.25 | 22.78 | 63.00 |
| `GET /api/v1/offline/practice-packages/{id}` | 20 | 20 | 0 | 16.39 | 21.94 | 20.25 | 28.46 | 42.60 |
| `POST /api/v1/offline/sync` (practice attempt) | 15 | 15 | 0 | 22.93 | 54.74 | 30.17 | 191.67 | 191.67 |
| `GET /api/v1/courses` (public catalog) | 20 | 20 | 0 | 10.95 | 16.32 | 13.61 | 25.11 | 30.95 |

- **Rate Limit Burst Check (`RateLimitFilter` / `KeyedRateLimiter`):** 6 consecutive invalid `POST /api/v1/auth/login` requests returned `[401, 401, 401, 429, 429, 429]` (`triggered429: true`).

Items not manually verified in a live browser yet: full manual walkthrough of the new assessment, grading, and instructor editor pages on a deployed production URL.

## Checks performed in this review

| Check | Observed result | What it proves / does not prove |
|---|---|---|
| `mvnw test -B -ntp` with JDK 25 and without `DB_URL` | **BUILD SUCCESS:** 1,043 run, 0 failures, 0 errors, 203 skipped; `ModularityTests` passed | Compilation, unit/service/MVC tests and module verification pass. PostgreSQL-dependent tests were skipped, so migration/locking/transaction paths are unverified by this run. |
| `mvnw clean test -B -ntp` | Stopped at `clean`: another process held `target/online-platform-0.0.1-SNAPSHOT.jar` | A file lock prevented a clean rebuild; this is an environment issue, not a test assertion failure. We did not stop the user's running process. |
| `frontend/npm run build` | **PASS**, 2,264 modules transformed | TypeScript and Vite production bundle build. Build warned that `VITE_API_BASE_URL` was unset and the bundle would fall back to localhost if deployed unchanged. |
| `frontend/npm run lint` | **PASS** | ESLint found no current errors. |
| Existing local servers, read-only GET | `GET /api/v1/courses?size=1` 200; `GET /api/v1/categories` 200; frontend `/` 200 | Basic availability only. The running processes were not established to correspond exactly to this uncommitted working tree. |
| `mvnw test -B -ntp -q` with `DB_URL` pointing to a fresh, disposable PostgreSQL 17 database | **PASS:** 1,047 tests, 0 failures, 0 errors, 0 skipped (110 fresh Surefire XML suites) | Flyway validated and applied V1–V17; the complete current Java suite, including DB integration and Modulith checks, passed on a clean database. This does not establish browser E2E or production deployment. |
| Browser Playwright / Lighthouse / NFR | **Not rerun in this review** | The existing scripts and evidence are historical. E2E cases need a disposable API database, test admin account and browser. |

## Test design and coverage limits

`src/test/java` contains unit, service, MVC/security, Modulith and PostgreSQL integration tests. The Java test suite skips DB tests if `DB_URL` is absent. `.github/workflows/ci.yaml` provisions PostgreSQL 17 and runs Maven `verify` for pull requests and pushes to `main` (and version tags), but currently has no frontend build/lint, Playwright or deployment job. The frontend Playwright suite mixes browser UI checks with direct API calls; direct API calls do not prove assessment or offline UI functionality.

The checked-out browser routes include catalog, authentication, account, instructor, learning/player and administration. The routes listed here are those of the earlier review. The later working tree also contains assessment, grading, instructor assessment editor, offline practice and account pages plus a PWA shell; see the latest verified run above and the architecture map. See [known issues](KNOWN_ISSUES.md) and [advanced evaluation](../final/ADVANCED_EVALUATION.md).

## Evidence still required for a final submission

1. Browser E2E on the final deployed build for learner, course owner and ADMIN, plus real assessment and offline/reconnect scenarios once implemented.
2. A current accessibility run (keyboard, screen reader, mobile, 200% zoom) and performance measurements with environment, sample size and baseline.
3. External verification of the deployment URL, secure demo accounts, sample data and release commit/tag.

### Database-run reproducibility note

The first DB run overlapped a compilation and failed at Spring context startup with `ClassNotFoundException: SyncOperationExecutor`; its class timestamp changed during the run. A second run reused that database and reported two assertion failures (`AdminCourseListingPostgresTest` ordering and `SyncReceiptPostgresTest` index count). Both focused tests passed after recreating the disposable database. The final **full** run after another clean database recreation passed all 1,047 tests with no skipped cases. Treat shared/dirty test databases and concurrent builds as test-isolation risks; no API defect was established by the two transient failures. The test logs are local review artifacts under the workspace's `tmp/srs-review/` directory, not release evidence committed to Git.

Older screenshots and `nfr-results.json` may be kept as historical evidence, but their date/source must appear next to any chart or claim that uses them.

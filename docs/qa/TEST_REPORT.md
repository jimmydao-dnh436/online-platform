# Verification report — current working tree

**Latest results:** 23 December 2026, first section below. The later sections are kept as history; the first of them dates from 12 December 2026 (local `feat/fix-backend`, HEAD `ec34b89` plus uncommitted changes). The 303-test, 10/11-Playwright and 5 December performance figures belong to an earlier source state and are **not current results**.

## Latest verified run (23 December 2026)

Branch `chore/readme-and-fixes` (Flyway V1–V25), against a real backend on a fresh PostgreSQL 17 database. The results were reported by the team and were not rerun while the documents were updated.

| Check | Observed result | What it proves / does not prove |
|---|---|---|
| Maven `clean verify` with PostgreSQL 17 | **1,327 tests, 0 failures, 0 errors, 0 skipped** | The backend suite passed, including the PostgreSQL integration tests. |
| Playwright core specs `01-happy-path`, `02-authz-negative`, `03-offline-sync`, `04-a11y-responsive` | **11/11 passed** | Learner, authorization-negative, offline sync API and keyboard/viewport flows against the real backend. |
| PWA spec `05-pwa-shell` (production build) | **2/2 passed** | The installed shell opens after network loss and every build chunk is available offline after the first visit. |
| Mocked-API UI specs `04-assessment-ui`, `06-offline-session`, `07-community`, `08-teaching` | **21/21 passed** | Screen behaviour only; no backend is involved. |
| HTTP spot checks | **51/51 passed** | Selected requests against the running backend. |

**Not verified:** upgrading a database that already holds data to V25, building and running the Docker images, the password reset flow end to end and deadline reminders end to end.

`04-a11y-responsive` writes its screenshots into the tracked folder `docs/qa/evidence/`, so running it changes files in the working tree; review or discard them before committing.

## Earlier verified run (21 December 2026, after the publish-grades removal)

Run on the working tree of branch `chore/readme-and-fixes` with uncommitted changes (Flyway V1–V23), not on a commit, so the exact sources cannot be restored from Git. This entry records the result reported by the team; it was not rerun while the documents were audited, and files may have changed since.

| Check | Observed result | What it proves / does not prove |
|---|---|---|
| `./mvnw verify` with PostgreSQL | **1,255 tests, 0 failures, 0 errors, 0 skipped** | The backend suite passed on that tree. It says nothing about the frontend, Playwright, Docker or deployment. |

## Earlier verified run (12 December 2026, after the assessment and offline batches)

Run on the local machine against a throwaway PostgreSQL 17 database, on the working tree that contains Flyway V1–V22. This section supersedes the 1,043/203-skipped and 1,047 figures below, which are kept as the history of earlier states.

| Check | Observed result | What it proves |
|---|---|---|
| `mvnw clean test` with DB variables set | **BUILD SUCCESS: 1,244 tests, 0 failures, 0 errors, 0 skipped**; `ModularityTests` passed | The complete Java suite, including PostgreSQL migration, constraint, locking and Modulith checks, passes on a clean database. One earlier run of the same session had one failure in `CourseLearnersRbacPostgresTest`, caused by a stale assertion about the teaching-assistant grants after V21; the test was updated and the full suite re-run. |
| Flyway on an existing demo database | V18–V22 applied on startup | The upgrade path from V17 works on data that already existed. |
| Playwright core specs `01-happy-path`, `02-authz-negative`, `03-offline-sync`, `04-a11y-responsive` against the rebuilt backend | **11 passed** | Learner, authorization-negative, offline sync API and responsive/accessibility flows. |
| `playwright.ui.config.ts` (`04-assessment-ui.spec.ts`, mocked API) | **3 passed** | Online assessment attempt and result, offline practice with reconnect sync, display settings. A first run failed because the offline practice route chunk was not preloaded; a one-line preload fix was applied and the test passed. |
| `playwright.pwa.config.ts` (`05-pwa-shell.spec.ts`, production build) | **1 passed** | The installed shell opens after network loss. |
| `frontend` eslint, `tsc -b`, `vite build` | Clean | Static checks and production bundle build. |

Not rerun in this review: Lighthouse, the NFR benchmark and screenshots. They remain historical evidence. Items on the manual browser check of the new assessment, grading and instructor editor pages were not performed.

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

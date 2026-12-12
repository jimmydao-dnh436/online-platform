# Playwright E2E Test Suite (`frontend/e2e/`)

Automated end-to-end test suite covering the full platform lifecycle (Auth, Course, Enrolment, Study Progress, Assessment & Grading, RBAC/TA, Offline-First Sync, Accessibility & Responsive).

---

## 1. Test Files Overview (11 tests / 4 files)

| File | Tests | Scope |
|---|---:|---|
| `01-happy-path.spec.ts` | 3 | **1A:** UI Register & Login (Learner `/user`, Admin `/admin`).<br>**1B:** Admin `/admin/users` user list.<br>**1C:** Full API E2E: Create/Publish Course → Enrol → Study 95% (`COMPLETED`) → `GRADED` Assessment → Submit → Grade Essay → Publish Grades → Verify final score (`9.5`). |
| `02-authz-negative.spec.ts` | 3 | UI route `Barrier` (`/user`, `/admin`); API permission matrix across 5 roles (Guest, Admin, Instructor, Learner A, Learner B); Teaching Assistant (TA) boundaries (`canGrade: false` vs `true`, team management & real essay grading). |
| `03-offline-sync.spec.ts` | 2 | **Hướng 7 (Offline-First):** `/learning/sync` furthest-wins (`IGNORED`/`APPLIED`), Lost ACK (`DUPLICATE`), payload conflict (`OPERATION_ID_REUSED`), batch > 100 (`400`); `/offline/*` guard (`PRACTICE` download/sync/duplicate vs `GRADED` blocked), token refresh, offline/logout session isolation, and `LOCKED` account rejection. |
| `04-a11y-responsive.spec.ts` | 3 | Keyboard-only login (`Tab`/`Enter`) & semantic landmarks (`<main>`, `<nav>`, labeled buttons); Responsive overflow & screenshots (`1280×720`, `768×1024`, `375×812`) + `200%` font scaling; Accessibility Preferences API (`/api/v1/me/preferences`). |
| `helpers.ts` | — | Shared test helpers: unique test account generator, Admin token cache, `429` rate-limit retry for `/auth/register` & `/auth/login`, UI login helper, and category helper. |

---

## 2. How to Run

Make sure Docker PostgreSQL, Backend (`http://localhost:8080`), and Frontend (`http://localhost:5173`) are running:

```powershell
# 1. Start DB & Backend (from project root, requires .env)
docker compose up -d
.\mvnw.cmd clean spring-boot:run
```

```powershell
# 2. Start Frontend (in another terminal)
cd frontend
npm install
npm run dev
```

```powershell
# 3. Run Playwright E2E suite & open HTML Report (requires ADMIN_USERNAME & ADMIN_PASSWORD)
cd frontend
$env:ADMIN_USERNAME="quynhan"
$env:ADMIN_PASSWORD="<your-admin-password>"
npx playwright test
npx playwright show-report
```

```powershell
# Run a single spec file (faster for targeted verification)
npx playwright test e2e/01-happy-path.spec.ts
npx playwright test e2e/02-authz-negative.spec.ts
npx playwright test e2e/03-offline-sync.spec.ts
npx playwright test e2e/04-a11y-responsive.spec.ts
```

> **Note on Rate Limit:** `RateLimitFilter` enforces **5 requests/minute/IP** on `/auth/login` and `/auth/register`. `helpers.ts` automatically waits `62s` and retries on HTTP `429`, so a full 11-test run takes ~5–6 minutes.

---

## 3. E2E Alignment with Latest Backend (`V7`–`V14`) & Frontend Admin

The Playwright suite (`frontend/e2e/`) was updated to match the latest Backend contracts, security filters, and upgraded Admin UI (**11/11 PASS**):

| File | E2E Scenario Updates | Reason (Backend / Frontend Changes) |
|---|---|---|
| `helpers.ts` | Added `62s` retry on HTTP `429` inside `registerAndLogin()` (matching `loginWithRetry`). | `RateLimitFilter` now enforces **5 req/min/IP** on `/auth/register`, `/forgot-password`, and `/reset-password` in addition to `/auth/login`. |
| `01-happy-path.spec.ts` | - Send `expectedVersion: course.version` on `PATCH .../visibility` (`PUBLISHED`).<br>- Updated `1B` (`/admin/users`) to verify the new `UserMgr.tsx` table (`Users` heading, `EMAIL` column, and rendered `Action` rows) instead of the legacy `<pre>` tag. | - `V9` added Course optimistic locking (`@NotNull expectedVersion`).<br>- `origin/frontend` (`d7549ea`) replaced the `<pre>` placeholder with a real table UI; `KI-03` was fixed in `UserRepository`. |
| `02-authz-negative.spec.ts` | - Send `expectedVersion: course.version` on all 3 visibility requests.<br>- **Added Guest public catalog check (`200`):** `GET /courses`, `GET /categories` without JWT.<br>- **Added unenrolled attempt check:** Learner B `POST /assessments/{id}/attempts` → `403 ASSESSMENT_FORBIDDEN`.<br>- **Expanded TA (`canGrade`) check:** real `ESSAY` quiz proving TA with `canGrade=false` gets `403 ASSESSMENT_FORBIDDEN`, and after `canGrade=true` succeeds with `200 GRADED`. | - `SecurityConfig` (`P3b`) opened public catalog `GET` routes (fixing `KI-07`).<br>- `V8` & `AssessmentExecutionService` now enforce full Assessment RBAC and TA `canGrade` permission. |
| `03-offline-sync.spec.ts` | - Send `expectedVersion: course.version` when publishing.<br>- **Added `V11` conflict check:** resending an existing `operationId` with a different payload (`590s != 570s`) → `200`, `results[0].status = REJECTED`, `code = OPERATION_ID_REUSED`.<br>- **Updated `PRACTICE` flow:** publish course & enrol learner first; send `localAttemptId` (`V13`) and verify Lost ACK (`APPLIED` → `DUPLICATE`).<br>- **Updated `GRADED` sync assertion:** `POST /offline/sync` returns `200` with `syncedCount = 0`, `results[0].status = REJECTED`, `code = OFFLINE_GRADED_SUBMISSION_FORBIDDEN` (`GET /practice-packages/{id}` still returns `403`).<br>- **Updated `LOCKED` account assertion:** `401 TOKEN_REVOKED` (was `403 ACCOUNT_LOCKED`). | - `V11` added SHA-256 `payload_digest` and per-account `(user_id, operation_id)` keys.<br>- `AssessmentApiAdapter` enforces `isEnrolled` before practice download/sync.<br>- `OfflineGuardService` (`V13`) uses per-item partial-success batch responses.<br>- `V10` (`AccountAdministrationService` + `AccountStateFilter`) bumps `auth_version` on lock, rejecting stale JWTs at the security filter with `401 TOKEN_REVOKED`. |
| `04-a11y-responsive.spec.ts` | Kept all 3 suites (Keyboard/Semantic Audit, Responsive `1280/768/375` + `200%` Zoom, Preferences API); inherits `429` register retry from `helpers.ts`. | Frontend Auth/Home routes and `/me/preferences` contract remained unchanged. |

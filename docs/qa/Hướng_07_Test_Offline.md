# Direction 7 Summary — Offline-First & Accessibility

*(Round 2 Update — `2026-12-12` on integration branch `feat/docs-qa-testing`, aligned with Backend `V7`–`V14` and `origin/frontend`)*

Direction 7 focuses on **safe offline-first learning** and **accessibility (WCAG 2.1 AA)**.

---

## 1. Implementation & Verification Matrix

| Area | Requirement / Mechanism | Backend | Frontend (PWA/UI) | Verification & Evidence (`2026-12-12`) |
|---|---|---|---|---|
| **Offline Progress Queue & Idempotency** | Operation queue (`SAVE_POSITION`, `COMPLETE_LESSON`), furthest-wins, Lost ACK deduplication (`DUPLICATE`), per-account isolation `(user_id, operation_id)` & SHA-256 `payload_digest` (`V11`, `OPERATION_ID_REUSED`) | **Done** (`SyncController`, `OfflineSyncService`, `V4` + `V11`) | **Pending UI/IndexedDB** (`KI-06`) | Playwright `03-offline-sync` (Test 1) **PASS**: `200s < 400s` → `IGNORED`, `570s` & `COMPLETE_LESSON` → `APPLIED`, Lost ACK retry → `DUPLICATE`, reused `operationId` with altered payload (`590s`) → `REJECTED (OPERATION_ID_REUSED)`, `101` ops → `400 SYNC_BATCH_TOO_LARGE` |
| **Offline Assessment Guard** | Enrolled learners (`isEnrolled`) can download & sync `PRACTICE` with `localAttemptId` (`V13`); block `GRADED` download (`403`) & reject `GRADED` items in batch sync (`200` + `REJECTED`); block `LOCKED` accounts (`V10`) | **Done** (`OfflineSyncController`, `OfflineGuardService`, `AssessmentApiAdapter`, `AccountStateFilter`) | **Pending UI** (`KI-06`) | Playwright `03-offline-sync` (Test 2) **PASS**: `PRACTICE` `APPLIED` → retry `DUPLICATE`, `GRADED` download `403` & sync `REJECTED (OFFLINE_GRADED_SUBMISSION_FORBIDDEN)`, `LOCKED` account rejected `401 TOKEN_REVOKED`. NFR (`2026-12-12`): `GET /offline/practice-packages/{id}` (`20/20 OK`, `p95 = 21.32 ms`), `POST /offline/sync` (`15/15 OK`, `p95 = 60.90 ms`). `ModularityTests` (`KI-04`) **PASS** |
| **Token Refresh & User Isolation** | Refresh expired access token (`15m`) on reconnect; logout clears session & redirects away from protected routes to prevent cross-user leakage | **Done** (`AuthController` `/refresh`, `/logout`, `auth_version` `V10`) | **Partial** (`api.ts` auto-refresh on `401`, `logout` clears `sessionStorage`, `<Barrier>` redirects to `/`; per-user IndexedDB pending) | Playwright `03-offline-sync` (Test 2) & `02-authz-negative` (UI Barrier) **PASS**: `/auth/refresh` `200`, `setOffline(true/false)` matches `navigator.onLine`, `Log Out` clears `sessionStorage` and redirects to `/` |
| **Preferences API (Font / Theme / Contrast)** | Read/save/reset `fontScale`, `theme`, `highContrast` with monotonic `revision` | **Done (`80..150` range)** (`PreferenceController`) | **Pending UI** (`KI-06`) | Playwright `04-a11y-responsive` (Test 3) **PASS** (`GET`/`PUT`/`POST reset` `200 OK`; `fontScale=200` returns `400` per `KI-10a`). NFR: `GET` `p95 = 20.06 ms`, `PUT` `p95 = 26.88 ms` |
| **Keyboard Navigation & Screen Reader** | Keyboard-only flow, clear focus, `<main>`/`<nav>` landmarks, labeled controls, `role="alert"` | N/A | **Done (on current pages)** | Playwright `04-a11y-responsive` (Test 1) **PASS** (`Tab`+`Enter` login, `Enter` opens Navbar menu, `0` unlabeled buttons). **Chrome Lighthouse Accessibility (`2026-12-12`)**: `/` = **`100/100`**, `/auth/login` = **`100/100`** (`0` failed audits); minor open item: `Esc` closes Navbar dropdown (`KI-10c`) |
| **Responsive & 200% Font Scaling** | No horizontal overflow across Mobile (`375px`), Tablet (`768px`), Desktop (`1280px`), and `200%` font scaling | N/A | **Partial** | `/auth/login` & `/auth/register` have `0px` overflow across all viewports & `200%` zoom; `/` overflows `101px` on Mobile `375px` and `/admin` overflows `142px` at `200%` (`KI-09`, evidence in `docs/qa/evidence/`) |

---

## 2. Conclusion
- **Backend Layer:** **100%** of core Direction 7 mechanisms (`V10` `auth_version`, `V11` `payload_digest` + per-account receipts, `V13` `localAttemptId` partial-success batch, `ModularityTests` `KI-04`) are complete, pass **11/11 E2E tests**, and meet low-latency NFRs (`p95 <= 60.90 ms` for all offline & preferences APIs).
- **Frontend Layer:** Current Auth/Home pages achieve **`100/100` Chrome Lighthouse Accessibility**; remaining items for full browser-level sign-off are integrating Offline/PWA/IndexedDB/Preferences UI (`KI-06`), fixing mobile/`200%` overflow (`KI-09`), and adding `Esc` dropdown close (`KI-10c`).

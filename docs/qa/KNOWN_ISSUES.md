# Known Issues — Tracking & Verification (`2026-12-12`)

## ✅ Resolved & Verified PASS (Round 2 — `2026-12-12`)

| ID | Issue | Resolution & Verification |
|---|---|---|
| **KI-01** | `GET /courses`, `POST /instructor/courses` returned `500` (`sub_title` column mismatch) | Added `@Column(name = "sub_title")` to `Course.java` — E2E `1C` & NFR `GET /courses` (`20/20 OK`, `p95 = 7.86 ms`) **PASS** |
| **KI-02** | `POST /categories/add` returned `409 CONCURRENT_UPDATE` | Removed manual `UUID.randomUUID()` in `CategoryEntity.of()` — E2E & NFR **PASS** |
| **KI-03** | `GET /api/v1/admin/users` (without `q`/`status`) returned `500` (`lower(:pattern)` on `null`) | Added `cast(:pattern as string)` in `UserRepository.searchByPattern()` — E2E `1B` (`/admin/users`) **PASS** |
| **KI-04** | `ModularityTests` failed (`offline` accessed internal repositories/DTOs of `user` & `assessment`) | Refactored `OfflineGuardService` to use `UserApi` & `AssessmentApi` (`P8`) — `.\mvnw.cmd test` **0 Errors** (`ModularityTests` **PASS**) |
| **KI-05** | `Assessment` services lacked Instructor/TA (`canGrade`) RBAC & enrolment check before `startAttempt` | Enforced RBAC (`V8`, `P1`) & `isEnrolled` — E2E `02-authz-negative` (unenrolled `403`, TA `canGrade=false` `403`, TA `canGrade=true` `200 GRADED`) **PASS** |
| **KI-07** | Public catalog routes returned `401` for Guest | `SecurityConfig` (`P3b`) opened `permitAll()` for `GET /courses`, `GET /courses/{slug}`, `GET /categories` — E2E & NFR **PASS** |
| **KI-08** | `"Go to Log In"` link pointed to `/auth/signin` | Updated to `/auth/login` in `Register.tsx` — **PASS** |
| **KI-09** | Horizontal overflow (`101px` on `/` at Mobile `375×812`, `142px` on `/admin` at `200%` font scale) | Resolved in merged Frontend (`f0205bb`: responsive `Navbar`, `AdminHome` flex-col + `min-w-0`) — Playwright `04-a11y-responsive` verified **`0px` overflow** across all 6 routes & viewports (`18` refreshed PNGs) — **PASS** |
| **KI-10b** | Auth form error messages lacked `role="alert"` | Added `role="alert"` in `LogIn.tsx` & `Register.tsx` — **PASS** |
| **KI-10d** | `/auth/login` lacked `<main>` landmark (Lighthouse `97/100`) | Wrapped content in `<main>` — Lighthouse Accessibility re-test (`2026-12-12`) scored **`100/100`** (`0` failed audits) |
| **KI-11a** | Duplicate Flyway migration versions `V3`/`V4` | Renumbered to `V5`/`V6` and aligned `V7`–`V14` (`ddl-auto: none`) — clean DB startup verified |
| **KI-11b** | Duplicate `flyway-database-postgresql` dependency in `pom.xml` | Removed duplicate entry — Maven build clean |
| **KI-12** | *(Regression from `origin/frontend` `d7549ea`)* `<Barrier>` commented out in `frontend/src/router.tsx`, allowing Guest access to `/user` & `/admin` and breaking logout redirect | Restored `<Barrier>` for `/user` & `/admin` in `router.tsx` — E2E `02-authz-negative` (UI Barrier) & `03-offline-sync` (Logout) **PASS** |

---

## ❌ Open Issues

| ID | Severity | Owner | Description | Suggested Fix |
|---|---|---|---|---|
| **KI-06** | High | Phúc / Nhân / Phú | Core Frontend (Catalog `/courses`, Learning Player `/learn`, Instructor Course Editor, Account/Forgot/Reset Password, and full Admin) is now integrated (`f0205bb`, `2264` modules build PASS); Assessment UI, Offline PWA/IndexedDB queue UI, and Accessibility Preferences UI remain pending integration | Integrate remaining Assessment, PWA/IndexedDB, and Preferences UI to complete full Browser UI acceptance |
| **KI-10a** | Medium | Phú | DB `font_scale` constraint allows `80..150`; `fontScale=200` returns `400 VALIDATION_ERROR` | Confirm whether `200%` is handled via browser zoom (keep `80..150`) or raise DB `CHECK` constraint to `200` via migration |
| **KI-10c** | Low | Nhân | Navbar account dropdown does not close on `Escape` key | Add `onKeyDown` handler for `Escape` to close dropdown and return focus to trigger button |

---

## Round 2 Verification Summary (`2026-12-12`)
- **Playwright E2E:** **11/11 PASS** (`0` Fail).
- **NFR Benchmark:** **11/11 PASS** (`10/10` APIs `2xx OK`, `p95 <= 132.14 ms`, Rate Limit `429` verified).
- **Chrome Lighthouse Accessibility:** `/` = **`100/100`**, `/auth/login` = **`100/100`**.
- **Backend Tests (`.\mvnw.cmd test`):** **582/675 PASS**, **0 Failures / 0 Errors** (`93` integration tests skipped when `DB_URL` is unset).

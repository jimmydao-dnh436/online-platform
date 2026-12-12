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
# 3. Run Playwright E2E suite & open HTML Report
cd frontend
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

## 3. Cập nhật kịch bản E2E theo Backend mới nhất (V7–V14)

Bộ kịch bản trong `frontend/e2e/` đã được đồng bộ với các thay đổi contract và bảo mật sau các đợt merge `V7`–`V14`:

| File | Thay đổi trong kịch bản E2E | Lý do thay đổi |
|---|---|---|
| `helpers.ts` | Thêm cơ chế retry chờ `62s` khi gặp HTTP `429` trong `registerAndLogin()` (tương tự `loginWithRetry`). | `RateLimitFilter` bản mới áp giới hạn **5 req/phút/IP** cho cả `/auth/register`, `/forgot-password`, `/reset-password` (không chỉ `/auth/login`). |
| `01-happy-path.spec.ts` | - Gửi kèm `expectedVersion: course.version` khi `PATCH .../visibility` (`PUBLISHED`).<br>- Cập nhật test `1B` (`/admin/users`) xác nhận tải danh sách sau khi fix `KI-03`. | `V9` bổ sung Optimistic Locking cho Course (`ChangeCourseVisibilityRequest` bắt buộc `@NotNull expectedVersion`). |
| `02-authz-negative.spec.ts` | - Gửi kèm `expectedVersion: course.version` ở cả 3 bước publish/kiểm tra ownership.<br>- **Thêm case Guest xem Catalog công khai (`200`):** `GET /courses`, `GET /categories` không cần JWT.<br>- **Thêm case chặn thi khi chưa ghi danh:** Learner B gọi `POST /assessments/{id}/attempts` → `403 ASSESSMENT_FORBIDDEN`.<br>- **Mở rộng case TA (`canGrade`):** tạo bài `ESSAY`, chứng minh TA `canGrade=false` chấm bài bị chặn `403 ASSESSMENT_FORBIDDEN`, sau khi Instructor cấp `canGrade=true` thì chấm thành công `200 GRADED`. | - `SecurityConfig` đã mở 3 route public catalog (fix `KI-07`).<br>- `V8` & `AssessmentExecutionService` đã thực thi đầy đủ RBAC cho Assessment và cờ `canGrade` của TA. |
| `03-offline-sync.spec.ts` | - Gửi kèm `expectedVersion: course.version` khi publish khóa học.<br>- **Thêm case `V11` (`OPERATION_ID_REUSED`):** gửi lại `operationId` cũ với payload khác (`590s != 570s`) → `200`, `results[0].status = REJECTED`, `code = OPERATION_ID_REUSED`.<br>- **Cập nhật luồng `PRACTICE`:** publish khóa học & enrol học viên trước khi tải gói đề; gửi kèm `localAttemptId` (`V13`) và kiểm tra mất ACK (`APPLIED` → `DUPLICATE`).<br>- **Cập nhật luồng `GRADED` sync:** `POST /offline/sync` trả `200` với `syncedCount = 0`, `results[0].status = REJECTED`, `code = OFFLINE_GRADED_SUBMISSION_FORBIDDEN` (`GET /practice-packages/{id}` vẫn trả `403`).<br>- **Cập nhật case tài khoản `LOCKED`:** đổi kỳ vọng từ `403 ACCOUNT_LOCKED` → `401 TOKEN_REVOKED`. | - `V11` thêm `payload_digest` (SHA-256) và cô lập biên nhận theo `(user_id, operation_id)`.<br>- `AssessmentApiAdapter` bắt buộc `isEnrolled` trước khi tải/đồng bộ gói `PRACTICE`.<br>- `OfflineGuardService` (`V13`) xử lý batch theo từng phần tử (`APPLIED`/`DUPLICATE`/`REJECTED`).<br>- `V10` (`AccountAdministrationService` + `AccountStateFilter`) tăng `auth_version` ngay khi khóa tài khoản nên token cũ bị chặn ở tầng Security với `401 TOKEN_REVOKED`. |
| `04-a11y-responsive.spec.ts` | Giữ nguyên 3 kịch bản (Keyboard/Semantic Audit, Responsive `1280/768/375` + Zoom `200%`, Preferences API); tự hưởng cơ chế retry `429` từ `helpers.ts`. | Frontend hiện chưa thay đổi route; API `/me/preferences` vẫn giữ nguyên contract. |

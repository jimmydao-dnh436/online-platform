# Báo cáo Kiểm thử & Đo lường NFR — Online Platform

---

## 1. Tóm tắt kết quả theo tầng kiểm thử

| Hạng mục | Lệnh / Công cụ | Tổng | Pass | Fail / Error | Skipped | Ghi chú chính |
|---|---|---:|---:|---:|---:|---|
| Backend Unit & Service Tests | `.\mvnw.cmd test` | 303 | 282 | 1 Error | 20 | 1 lỗi kiến trúc `ModularityTests`; 20 DB integration tests skip khi chưa set `DB_URL` |
| Frontend Production Build | `cd frontend && npm run build` | 1 | 1 | 0 | 0 | `vite build` 2180 modules trong 1.75s |
| Playwright E2E + Offline + A11y | `cd frontend && npx playwright test` | 11 | 10 | 1 | 0 | Sau khi sửa `KI-01`, `KI-02`, `event_publication`: **10/11 PASS**; chỉ còn `1B` (`/admin/users`) FAIL do `KI-03` |
| Chrome Lighthouse (Accessibility) | `npx lighthouse` (`/` & `/auth/login`) | 2 | 2 | 0 | 0 |  |
| NFR Benchmark & Rate Limit | `node docs/qa/nfr-benchmark.mjs` | 11 | 10 | 1 | 0 | Đo đợt trước khi sửa `KI-01` (`GET /courses` lúc đó trả `500`); toàn bộ API khác p95 < 150ms |

---

## 2. Chi tiết Kiểm thử E2E bằng Browser (Playwright)

| Test ID | Nội dung kiểm thử | Kết quả | Chi tiết |
|---|---|---|---|
| `01-happy-path` (`1A`) | UI Register (`/auth/register`) + UI Login Learner (`/user`) & Admin (`/admin`) | **PASS** | Chuyển hướng đúng role, lưu JWT vào `sessionStorage` |
| `01-happy-path` (`1B`) | UI Admin `/admin/users` tải danh sách tài khoản | **FAIL** | API `GET /api/v1/admin/users` (không truyền `q`, `status`) trả **HTTP 500** |
| `01-happy-path` (`1C`) | E2E Course → Publish → Enrol → Study 95% → Assessment → Grade → Publish Grades | **PASS** | Chạy thông toàn bộ luồng sau khi sửa `KI-01`, `KI-02` và bật `ddl-auto: update` tạo `event_publication` |
| `02-authz-negative` (UI) | `Barrier` chặn Guest vào `/user`, `/admin` và chặn `USER` vào `/admin` | **PASS** | Redirect đúng về `/` (Guest) và `/user` (`USER`) |
| `02-authz-negative` (API) | Phân quyền chéo (Admin, Instructor, Learner A/B, Guest) | **PASS** | Guest `401`, non-admin `403`, sửa course người khác `403`, `DRAFT` `409`, `ENROLMENT_FORBIDDEN` `403`, `NOT_ENROLLED` `403`, `<90%` `422`, `FORBIDDEN_ATTEMPT` `403`, `MAX_ATTEMPTS_EXCEEDED` `403` |
| `02-authz-negative` (TA) | Phân quyền Trợ giảng (`canGrade: false/true`, team, enrolment) | **PASS** | Outsider bị chặn `403`, TA không tự nâng quyền `403`, TA không tự enrol `403`, TA xem được `learners` `200`, Owner cấp `canGrade: true` `200` |
| `03-offline-sync` (1) | Learning Sync (`SAVE_POSITION` furthest-wins, lost ACK `DUPLICATE`, batch > 100) | **PASS** | `200s < 400s` → `IGNORED`, `570s` → `APPLIED`, `COMPLETE_LESSON` → `APPLIED`, gửi lại cùng `operationId` → `DUPLICATE`, `101` ops → `400 SYNC_BATCH_TOO_LARGE` |
| `03-offline-sync` (2) | Offline Assessment Guard (`PRACTICE`, `GRADED`, `LOCKED`) & Token Refresh | **PASS** | `PRACTICE` sync `200`, `GRADED` bị chặn `403`, user `LOCKED` bị chặn `403 ACCOUNT_LOCKED`, refresh token & logout xóa `sessionStorage` PASS |
| `04-a11y-responsive` (1) | Điều hướng bàn phím (`Tab` + `Enter`) & semantic audit | **PASS** | Đăng nhập bằng bàn phím thành công, có `<main>` và `<nav>`, 0 button thiếu nhãn trên `/user` |
| `04-a11y-responsive` (2) | Responsive (`1280px`, `768px`, `375px`) & cỡ chữ `200%` | **PASS** (đã ghi số đo overflow) | Xem bảng mục 3 bên dưới & ảnh trong `docs/qa/evidence/` |
| `04-a11y-responsive` (3) | Preferences API (`GET`, `PUT` `fontScale=150`/`DARK`/`highContrast`, `reset`) | **PASS** | `200 OK`; `fontScale=200` trả `400` theo giới hạn DB `80..150` |

---

## 3. Kết quả Responsive & Cỡ chữ 200%

Số đo `document.documentElement.scrollWidth - window.innerWidth` (tràn ngang `> 0px` là lỗi layout):

| Màn hình / Route | Desktop `1280×720` | Tablet `768×1024` | Mobile `375×812` | Cỡ chữ `200%` (`1280×720`) |
|---|---:|---:|---:|---:|
| `/` (`Home`) | `0px` (OK) | `0px` (OK) | **`101px` (Tràn ngang)** | — |
| `/auth/login` | `0px` (OK) | `0px` (OK) | `0px` (OK) | `0px` (OK) |
| `/auth/register` | `0px` (OK) | `0px` (OK) | `0px` (OK) | — |
| `/admin` | — | — | — | **`142px` (Tràn ngang)** |

Bằng chứng ảnh chụp đã lưu tại `docs/qa/evidence/` (gồm 11 ảnh Responsive/200% và 2 ảnh báo cáo Lighthouse: `lighthouse-a11y-home.png`, `lighthouse-a11y-login.png`).

- **Kết quả Chrome Lighthouse Accessibility:**
  - `/` (`http://localhost:5173/`): **100 / 100** (`0` audit lỗi).
  - `/auth/login` (`http://localhost:5173/auth/login`): **97 / 100** (`1` audit lỗi: `landmark-one-main` — trang chưa bọc nội dung trong thẻ `<main>`).

---

## 4. Kết quả đo NFR thực tế (`docs/qa/nfr-results.json`)

Đo trực tiếp trên `http://localhost:8080` ngày `2026-12-05`:

| Endpoint / Kịch bản | Mẫu | OK | Lỗi | Min (ms) | Avg (ms) | p50 (ms) | p95 (ms) | Max (ms) |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| `POST /api/v1/auth/login` (BCrypt + JWT) | 4 | 4 | 0 | 80.12 | 101.23 | 86.69 | 146.67 | 146.67 |
| `GET /api/v1/auth/me` | 30 | 30 | 0 | 5.39 | 7.71 | 7.46 | 11.92 | 12.97 |
| `GET /api/v1/me/preferences` | 30 | 30 | 0 | 5.31 | 7.26 | 6.65 | 9.97 | 17.81 |
| `PUT /api/v1/me/preferences` | 20 | 20 | 0 | 11.21 | 34.31 | 35.56 | 49.27 | 54.72 |
| `GET /api/v1/categories` | 20 | 20 | 0 | 6.89 | 12.12 | 9.59 | 21.01 | 25.77 |
| `GET /api/v1/admin/dashboard` | 20 | 20 | 0 | 13.47 | 19.39 | 18.09 | 24.63 | 29.90 |
| `GET /api/v1/admin/users?q=quynhan&status=ACTIVE` | 20 | 20 | 0 | 6.46 | 7.53 | 6.87 | 8.18 | 15.82 |
| `GET /api/v1/offline/practice-packages/{id}` | 20 | 20 | 0 | 9.91 | 12.40 | 11.88 | 14.30 | 17.12 |
| `POST /api/v1/offline/sync` (practice attempt) | 15 | 15 | 0 | 13.27 | 28.22 | 19.46 | 57.33 | 57.33 |
| `GET /api/v1/courses` (lỗi `sub_title`) | 5 | 0 | 5 (500) | 21.00 | 35.69 | 37.68 | 42.87 | 42.87 |

- **Kiểm tra Security Rate Limit (`RateLimitFilter`):** Gửi 6 request `POST /api/v1/auth/login` liên tiếp sai mật khẩu trong < 5s → kết quả `[401, 429, 429, 429, 429, 429]` → kích hoạt chống brute-force thành công sau 5 lần/phút/IP (`CAPACITY = 5`).

# Ghi chú thay đổi & Bàn giao phần QA / Testing (Tây — `feat/docs-qa-testing`)

---
## 1. Các thay đổi ĐÃ HOÀN THIỆN

### 1.1. Sửa xung đột Flyway Migration (`src/main/resources/db/migration/`)
- **Thay đổi:**
  - `V3__create_user_preferences.sql` → đổi tên thành `V5__create_user_preferences.sql`
  - `V4__create_assessment_tables.sql` → đổi tên thành `V6__create_assessment_tables.sql`
- **Lý do:** Trước khi đổi tên, thư mục migration có 2 file cùng phiên bản `V3` và 2 file cùng phiên bản `V4`, khiến Spring Boot không khởi động được với database mới (`Found more than one migration with version 3`).
- **Vì sao giữ `V3__course_and_interaction` và `V4__learning_and_admin` trước `V5`/`V6`:** `V4__learning_and_admin.sql` có khóa ngoại tham chiếu trực tiếp tới bảng `courses` và `lessons` trong `V3__course_and_interaction.sql`, nên giữ nguyên thứ tự `V1 → V2 → V3 → V4` rồi mới chạy `V5`, `V6`.
- **Lưu ý cho mọi người khi pull về:** Chạy `.\mvnw.cmd clean spring-boot:run` (bắt buộc có `clean` để Maven xóa bản copy `V3`/`V4` cũ còn nằm trong `target/classes`).

### 1.2. Cập nhật hướng dẫn chạy Frontend (`README.md`)
- Thêm bước `npm install` trước `npm run dev` trong mục `Run frontend` để thành viên mới clone về cài đủ `node_modules` trước khi chạy Vite.

### 1.3. Kết quả kiểm thử, đo NFR & Danh sách lỗi phát hiện (`docs/qa/`)
- `docs/qa/TEST_REPORT.md`: Tổng hợp kết quả chạy thực tế trên nhánh tích hợp `feat/docs-qa-testing`:
  - Backend unit/service tests (`.\mvnw.cmd test`): **282/303 PASS**, 0 Failures, **1 Error** (`ModularityTests`), **20 Skipped** (integration tests cần `DB_URL`).
  - Frontend production build (`npm run build`): **PASS** (`1.75s`).
  - Playwright E2E + Offline + A11y: **5/11 PASS, 6/11 FAIL** (đã có đủ 4 vai trò Admin/Instructor/TA/Student; các fail do 3 lỗi chặn tích hợp thật ở Backend).
  - Chrome Lighthouse Accessibility: **`/` đạt 100/100**, **`/auth/login` đạt 97/100** (lỗi thiếu `<main>` landmark).
  - Đo hiệu năng NFR & Responsive/Zoom 200% kèm ảnh chụp minh chứng.
- `docs/qa/KNOWN_ISSUES.md`: Danh sách **11 lỗi/tồn đọng (`KI-01` → `KI-11`)** có dẫn file, cách tái hiện, nguyên nhân và gợi ý cách sửa cho từng chủ module (**Minh, Phú, Hạnh, Phúc, Nhân**).
- `docs/qa/Hướng_07_Test_Offline.md`: Tổng hợp tiến độ & mức độ đạt của **Hướng 7 (Offline-First & Accessibility)** giữa Backend và Frontend.
- `docs/qa/nfr-benchmark.mjs` & `docs/qa/nfr-results.json`: Script Node đo thời gian phản hồi thực tế (`p50`, `p95`, `max`) và kiểm tra `RateLimitFilter` (`429` sau 5 lần login sai/phút).
- `docs/qa/evidence/`: **13 ảnh PNG** (11 ảnh Responsive `1280×720`/`768×1024`/`375×812` + cỡ chữ `200%`, và 2 ảnh báo cáo Lighthouse `lighthouse-a11y-home.png`, `lighthouse-a11y-login.png` kèm file HTML/JSON gốc).
- `docs/qa/CONTRIBUTION_AND_DEMO_SCRIPT.md`: Thống kê commit thực tế (`git shortlog`), kịch bản demo 7–8 phút và checklist kiểm tra link bàn giao.

### 1.4. Bộ khung Playwright E2E (`frontend/playwright.config.ts`, `frontend/e2e/`, `frontend/package.json`)
*(Có thể đẩy kèm đợt này để team chạy lại sau khi fix lỗi, hoặc giữ riêng cho lần đẩy cuối tùy nhóm thống nhất)*
- Đã cài `@playwright/test` (`1.65.2`) và viết sẵn 4 kịch bản tự động:
  - **`frontend/e2e/01-happy-path.spec.ts`** — Kiểm thử 3 luồng chính:

      + **1A (Browser UI):** Đăng ký (`/auth/register`) và đăng nhập phân luồng Learner (`/user`) & Admin (`/admin`).

      + **1B (Browser UI):** Tải danh sách người dùng tại `/admin/users` (ghi nhận lỗi `HTTP 500` do `KI-03`).

      + **1C (API E2E):** Chuỗi nghiệp vụ end-to-end từ tạo/publish khóa học → đăng ký học → học đạt tiến độ 95% → tạo/publish đề `GRADED` → nộp bài → chấm tự luận → công bố và xem điểm.
  - `02-authz-negative.spec.ts`: `Barrier` UI (`/user`, `/admin`) và kiểm tra sai tài khoản / sai quyền.
  - `03-offline-sync.spec.ts`: Sync tiến độ (`IGNORED`/`APPLIED`/`DUPLICATE` khi mất ACK, batch > 100), Offline Guard (`PRACTICE` vs `GRADED`, `LOCKED`), refresh token & logout xóa session.
  - `04-a11y-responsive.spec.ts`: Điều hướng bàn phím (`Tab`/`Enter`), semantic HTML, đo tràn ngang Responsive (`1280/768/375`), Zoom `200%` và Preferences API (`/api/v1/me/preferences`).

---

## 2. Các mục  CHỜ team hoàn thiện 

1. **Test  E2E luồng Course → Study → Assessment (`01-happy-path` `1C`, `02`, `03`):**
   - Hiện đang bị chặn bởi 3 lỗi Critical đã ghi rõ trong `docs/qa/KNOWN_ISSUES.md`:
     - **`KI-01` (Minh):** `Course.java` thiếu `@Column(name = "sub_title")` dẫn đến `POST /api/v1/instructor/courses` và `GET /api/v1/courses` bị **HTTP 500**.
     - **`KI-02` (Minh):** `CategoryEntity.of()` gán tay `UUID.randomUUID()` trên field `@GeneratedValue` gây **HTTP 409** khi tạo Category (`POST /api/v1/categories/add`).
     - **`KI-03` (Phú):** `UserRepository.searchByPattern()` lỗi `lower(:pattern)` với `null` khiến `GET /api/v1/admin/users` bị **HTTP 500**.
2. **Test Offline / Reconnect / Đổi user / Mất ACK trên giao diện Browser (cùng Phúc):**
   - Backend (`/api/v1/learning/sync`, `/api/v1/offline/*`) đã sẵn sàng, nhưng Frontend chưa có Service Worker / IndexedDB queue / UI đồng bộ để bấm test trực tiếp trên trình duyệt.
3. **Test Screen Reader (NVDA) & Responsive / Zoom 200% toàn bộ màn hình mới (cùng Nhân):**
   - Hiện đã test các trang Auth/Home/Admin cơ bản (phát hiện tràn ngang `101px` tại `/` trên Mobile `375px` và `142px` tại `/admin` ở `200%`); cần chờ ghép xong các trang Course/Study/Assessment và fix responsive để kiểm tra tiếp.


---

## 3. Cách chạy 

```powershell
# 1. Dựng DB & chạy Backend (nhớ tạo file .env theo README.md trước)
docker compose up -d
.\mvnw.cmd clean spring-boot:run
```

# 2. Chạy Frontend (terminal khác)
```powershell
cd frontend
npm install
npm run dev
```
# 3. Chạy bộ test Playwright (E2E) & xem  Report
```powershell
cd frontend
npx playwright test
npx playwright show-report
```
# 4. Chạy lại đo hiệu năng NFR 
```powershell
cd ..
node docs/qa/nfr-benchmark.mjs
```


# Tiến độ hiện tại & Hướng dẫn Bàn giao làm tiếp (Nhánh `feat/fix-backend`)

> **Historical planning snapshot (10 December 2026).** The status labels and test counts below were not refreshed for the 12 December working tree. The current-source status and verification are in [the final report draft](../final/FINAL_REPORT.md) and [test report](../qa/TEST_REPORT.md); `ModularityTests` now passes in the no-DB test run. Do not use the below “CHƯA BẮT ĐẦU” entries as current delivery status.

- **Cập nhật:** 10/12/2026
- **Nhánh làm việc:** `feat/fix-backend` (tất cả code đã làm đều đã được gom thẳng vào thư mục repo `online-platform/` này — teammate chỉ cần `git pull` nhánh `feat/fix-backend` về là làm tiếp trực tiếp trên repo, không cần bất kỳ công cụ hay thư mục phụ nào bên ngoài).
- **Tài liệu đặc tả kỹ thuật đi kèm (chỉ 2 file duy nhất trong `docs/plan/`):**
  1. `docs/plan/TIEN-DO-VA-BAN-GIAO.md` *(file này)* — Trạng thái thực tế, phần nào đã xong, phần nào cần code tiếp và cách chạy test.
  2. [PLAN-CHI-TIET.md](./PLAN-CHI-TIET.md) — Toàn bộ quyết định thiết kế `D1–D16`, ma trận 16 quyền RBAC và đặc tả chi tiết từng PR từ `P0` đến `P11`.

> **Yêu cầu từ chủ nhánh:** Tập trung **hoàn thiện toàn bộ các phần code còn lại và chạy pass hết 100% test trước**; phần cập nhật tài liệu API/use-case (`docs/api/*`, `docs/use-cases/*`, `P12`) chủ nhánh sẽ tự cập nhật sau.

---

## 1. Bảng tổng hợp Tiến độ các Gói công việc (PR)

| PR | Module | Migration | Trạng thái trên nhánh hiện tại | Việc cần làm tiếp |
|---|---|---|---|---|
| **P0** | Hạ tầng (`event_publication`, `ApiExceptionHandler`, `PostgresIntegrationTest`, `ConcurrentRunner`) | `V7` | **ĐÃ XONG 100%** | Không |
| **R0** | Lõi RBAC (`roles`, `permissions`, `role_permissions`, `AccessPolicy`, `RolePermissionRegistry`, `JwtPermissionAuthoritiesConverter`, `CourseApi.courseRolesOf`) | `V8` | **ĐÃ XONG 100%** *(đã xử lý toàn bộ góp ý review `S1–S5`)* | Không |
| **P3a + P3b** | Account & Security (`UserApi`, 3 GET public, `users.auth_version`, `AccountStateFilter`, nối converter RBAC, forgot/reset sau commit không log token, `RateLimitFilter` 4 route + dọn bucket, CORS property, map 409) | `V10` | **ĐÃ XONG 100%** | Không |
| **P10** | Interaction (`claimed_at` + `FOR UPDATE SKIP LOCKED`, dedup notification, lọc user bị khóa qua `UserApi`, kiểm quyền sửa comment, batch insert) | `V14` | **ĐÃ XONG 100%** | Không |
| **P4** | Learning Offline Sync (`(user_id, operation_id)` + `payload_digest`) & RBAC Learning | `V11` | **ĐÃ XONG 85%** *(đã xong toàn bộ logic sync `V11` + unit/Postgres/upgrade tests)* | Chỉ còn **áp RBAC cho Learning** (`learning:study`, `enrolment:self`, `course:learners:read`) |
| **P2** | Course Lifecycle, `@Version` + `expectedVersion`, `hidden_by_admin`, khóa nội dung sau `DRAFT`, Team & RBAC Course | `V9` | **ĐÃ XONG 60%** *(đã xong Bước 1–4: public GET, bỏ delete category, `AdminCategoryController`, `V9` version + `hidden_by_admin`, `SLUG_CONFLICT`, khóa Category `FOR SHARE` + 6 lớp test mới)* | Làm nốt **Bước 5** (`SectionService`/`LessonService`), **Bước 7** (`CourseTeamService` khóa Course + `UserApi`) và **áp RBAC cho Course** |
| **P1** | Assessment: Áp RBAC cho toàn bộ endpoint hiện có | — | **CHƯA BẮT ĐẦU** | Làm theo mục `P1` trong `PLAN-CHI-TIET.md` |
| **P5** | Learning: Gom apply tiến độ và ghi receipt vào cùng 1 transaction (`SyncOperationExecutor`) | — | **CHƯA BẮT ĐẦU** | Làm ngay sau khi gắn xong RBAC ở `P4` |
| **P6** | Assessment: Vòng đời attempt, khóa `PESSIMISTIC_WRITE`, `deadline_at`, `@Version`, chấm essay từng phần | `V12` | **CHƯA BẮT ĐẦU** | Làm sau `P1` |
| **P7** | Assessment: Các endpoint đọc/chấm mới cho Frontend | — | **CHƯA BẮT ĐẦU** | Làm sau `P6` |
| **P8** | Offline Practice: Mở `AssessmentApi`, gỡ toàn bộ import nội bộ từ `offline` (**làm xanh `ModularityTests` KI-04**), kiểm enrolment, `local_attempt_id` | `V13` | **CHƯA BẮT ĐẦU** | Làm sau `P6` |
| **P9** | Admin: Moderation visibility khóa học (`hidden_by_admin`), khóa user, `@Version` + partial unique index cho `content_reports` | `V15` | **CHƯA BẮT ĐẦU** | Làm sau khi `P2` hoàn tất |
| **P11** | Accessibility: `GET /me/preferences` không auto-insert, `PUT` upsert nguyên tử `ON CONFLICT`, `@NotNull` DTO | — | **CHƯA BẮT ĐẦU** | Độc lập, có thể làm bất cứ lúc nào |

> **Lưu ý về `ModularityTests` hiện tại:** Kết quả chạy full suite gần nhất trên PostgreSQL 17 (`V1 → V14`, không mock DB): **668 tests run, 0 Failures, 0 Skipped, 1 Error** duy nhất là lỗi đã biết từ baseline ở `ModularityTests` (`KI-04`: module `offline` đang import trực tiếp `assessment` và `user`). Lỗi này sẽ được giải quyết dứt điểm ở gói **`P8`** — tuyệt đối không tắt `ModularityTests` hay mở `@ApplicationModule(OPEN)` trên `assessment`/`user` để làm xanh giả.

---

## 2. Thứ tự làm tiếp gợi ý cho Teammate (Gọn & ít đụng file nhất)

### Giai đoạn 1 — Khép gọn 2 phần đang làm dở (`P4` và `P2`)
1. **Hoàn tất nốt 15% của `P4` (module `learning`):**
   - Gắn `@PreAuthorize("hasAuthority('enrolment:self')")` vào `POST` và `DELETE /api/v1/learning/courses/{courseId}/enrolment` trong `EnrolmentController`.
   - Đưa `AccessPolicy` vào `LearningContextLoader.loadForLearner(...)` để kiểm `Permission.LEARNING_STUDY` cho `RoleCode.STUDENT`, và vào `CourseLearnersService.learners(...)` để kiểm `Permission.COURSE_LEARNERS_READ` qua `courseApi.courseRolesOf(courseId, callerId)` (nhớ kiểm tra test hiện có của `CourseLearnersServiceTest` để đồng bộ kỳ vọng quyền của TA).
2. **Hoàn tất nốt 40% của `P2` (module `course` — xem chi tiết mục `P2` trong [PLAN-CHI-TIET.md](./PLAN-CHI-TIET.md)):**
   - **Bước 5 (`SectionService` & `LessonService`):** Lấy khóa ghi hàng `Course` (`courseAccess`) trước mọi thao tác thay đổi chương/bài; nếu `course.getStatus() != CourseStatus.DRAFT` thì trả `409 COURSE_CONTENT_LOCKED`. Mở rộng `PATCH` lesson nhận `contentUrl` và `content` (giữ nguyên `contentType`, `null` giữ cũ, chuỗi rỗng xóa về `null`), sau đó kiểm tra trạng thái cuối (`VIDEO` có HTTP/HTTPS URL hợp lệ có host + `durationSeconds > 0`; `TEXT` có `content`; `DOCUMENT`/`SLIDES` có HTTP/HTTPS URL hợp lệ).
   - **Bước 7 (`CourseTeamService`):** Giữ khóa ghi hàng `Course` (`FOR UPDATE`) trước khi đếm và thêm TA để chống race vượt giới hạn thành viên; kiểm tra `userApi.isActive(request.userId())` trước khi thêm.
   - **Áp RBAC Course:** Đổi `CourseAccess` sang kiểm `AccessPolicy` theo `Permission` (`COURSE_UPDATE`, `COURSE_CONTENT_UPDATE`, `COURSE_VISIBILITY`, `COURSE_TEAM_MANAGE`); gắn `@PreAuthorize("hasAuthority('course:create')")` ở tạo/liệt kê khóa của instructor và `@PreAuthorize("hasAuthority('category:manage')")` ở `CategoryController` / `AdminCategoryController`.

### Giai đoạn 2 — Triển khai các gói PR còn lại (Có thể chia cho nhiều người làm song song)
Sau khi xong Giai đoạn 1, 4 cụm dưới đây hoàn toàn tách biệt phạm vi file:
- **Cụm Learning (`P5`):** Viết `SyncOperationExecutor` (`REQUIRES_NEW`) gom `StudyService` + ghi receipt vào cùng 1 transaction.
- **Cụm Accessibility (`P11`):** Sửa `PreferenceService` + DTO (`GET` trả mặc định không `INSERT`, `PUT` dùng `INSERT ... ON CONFLICT (user_id) DO UPDATE`, wrapper `@NotNull`).
- **Cụm Admin (`P9` — Migration `V15`):** Sửa `CourseModerationService` / `CourseApiAdapter.changeVisibilityByAdmin` gắn với cờ `hidden_by_admin` & điều kiện publish, gắn `@PreAuthorize("hasAuthority('course:moderate')")`; thêm `@Version` cho `ContentReportEntity` + partial unique index chống báo cáo `OPEN` trùng; thêm test Postgres cho `GET /admin/users`.
- **Cụm Assessment & Offline (`P1 → P6 [V12] → P7 → P8 [V13]`):** Áp RBAC cho Assessment (`P1`) → khóa hàng chống race `maxAttempts` + `deadline_at` + `@Version` + chấm essay từng phần (`P6`) → thêm 4 endpoint GET phục vụ FE (`P7`) → tách `AssessmentApi` & dọn sạch module `offline` kèm `local_attempt_id` (`P8`). **Ngay sau `P8`, `ModularityTests` sẽ xanh và toàn bộ `./mvnw verify` đạt 0 Failure, 0 Error.**

---

## 3. Hướng dẫn chạy Kiểm thử trên máy Teammate

1. **Khởi động PostgreSQL 17 cho test** (có thể dùng `docker-compose.yml` có sẵn hoặc chạy một container Postgres 17 rời cho test):
   ```bash
   docker run -d --name la-test-pg -e POSTGRES_USER=postgres -e POSTGRES_PASSWORD=postgres -e POSTGRES_DB=la_test -p 55432:5432 postgres:17
   ```
2. **Đặt biến môi trường trước khi chạy Maven** *(PowerShell ví dụ — không commit file `.env`)*:
   ```powershell
   $env:DB_URL = "jdbc:postgresql://localhost:55432/la_test"
   $env:DB_USERNAME = "postgres"
   $env:DB_PASSWORD = "postgres"
   $env:JWT_SECRET = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWYwMTIzNDU2Nzg5YWJjZGVm"
   ```
   *(Lưu ý: Trong `.gitignore` của repo có dòng `src/main/resources/application.yaml`; nếu sửa `application.yaml`, nhớ dùng `git add -f src/main/resources/application.yaml` để thay đổi cấu hình không bị sót khi commit).*
3. **Chạy test mục tiêu và toàn bộ dự án:**
   ```powershell
   # Chạy 1 lớp test cụ thể
   .\mvnw.cmd "-Dtest=AuthFlowIntegrationTest" test

   # Chạy toàn bộ test (và kiểm chứng tích hợp cuối cùng sau P8)
   .\mvnw.cmd test
   .\mvnw.cmd verify
   ```

---

## 4. Quy ước bắt buộc của Dự án (Tóm tắt từ `CLAUDE.md`)
- **Stack:** Java 25, Spring Boot 4.1.2, Spring Data JPA, Spring Security (OAuth2 Resource Server JWT), Spring Modulith 2.1.1, Flyway, PostgreSQL 17.
- **Ranh giới Module:** Chỉ giao tiếp qua interface/DTO/event ở package gốc của module (`CourseApi`, `LearningApi`, `UserApi`, `AssessmentApi`, hoặc `shared`). Giữ `entity`, `repository`, `service`, `controller DTO` ở phạm vi nội bộ module. Truyền `UUID` qua biên module, không tạo FK/JPA relation xuyên module.
- **Migration & Kiểm thử:** Không sửa các file migration đã phát hành (`V1`–`V6`); thêm migration mới theo đúng số đã phân bổ (`V7`–`V15`). Mọi logic khóa đồng thời, constraint PostgreSQL và nâng cấp dữ liệu cũ phải có integration test kế thừa `PostgresIntegrationTest` và dùng `ConcurrentRunner` (`CountDownLatch`/`CyclicBarrier`), không dùng `sleep`.
- **Bảo mật:** Không đọc/ghi/log secret, password, JWT hay reset token ra log hoặc code/test output.

# Plan kỹ thuật chi tiết sửa Backend LearnAnywhere (Toàn bộ Module & Course)

> **Design/history, not current implementation status.** Several fixes specified below are already in the 12 December `feat/fix-backend` working tree. See [current architecture/API inventory](../final/ARCHITECTURE_AND_API.md), [final report draft](../final/FINAL_REPORT.md) and [verification report](../qa/TEST_REPORT.md) before using this plan to claim an open defect.

> Tài liệu này gộp trọn vẹn toàn bộ đặc tả kỹ thuật backend: **Quyết định thiết kế `D1–D16`**, **Ma trận phân quyền RBAC 16 quyền**, **Hợp đồng chi tiết 7 bước của Module Course**, và **Đặc tả từng PR từ `P0` đến `P11`**.
> Xem tiến độ hiện tại và checklist các việc cần code tiếp tại [TIEN-DO-VA-BAN-GIAO.md](./TIEN-DO-VA-BAN-GIAO.md).

---

## 1. Bối cảnh & 4 nhóm lỗi mục tiêu

1. **Phân quyền & Phiên đăng nhập:**
   - `Assessment` chưa kiểm quyền (mọi `USER` đăng nhập đều có thể tự tạo đề, tự chấm điểm tối đa rồi công bố điểm).
   - `Offline` chưa kiểm enrolment.
   - Access token (JWT 15 phút) của tài khoản vừa bị khóa hoặc vừa đổi/đặt lại mật khẩu vẫn tiếp tục dùng được cho tới khi hết hạn.
2. **Toàn vẹn dữ liệu & Xử lý đồng thời (Concurrency):**
   - Race condition vượt trần `maxAttempts` khi bắt đầu làm bài thi đồng thời.
   - Receipt của `POST /learning/sync` chưa gắn theo `(user_id, operation_id)` và chưa lưu fingerprint payload.
   - Job nhắc deadline (`DeadlineReminderService`) có thể gửi thông báo trùng khi chạy chồng hoặc chạy nhiều instance.
   - `GET /me/preferences` lần đầu tự `INSERT` gây race `500` khi 2 request đến cùng lúc.
3. **Luồng nghiệp vụ:**
   - Admin chuyển khóa học `DRAFT → HIDDEN → PUBLISHED` làm bỏ qua điều kiện kiểm tra publish của chủ khóa.
   - Chấm điểm một câu tự luận (`ESSAY`) đóng luôn attempt kể cả khi còn câu tự luận khác chưa chấm.
   - `timeLimitMinutes` chưa được áp dụng lúc nộp bài.
4. **Hạ tầng & Ranh giới Module:**
   - Thiếu bảng `event_publication` cho Spring Modulith JPA event registry khi `ddl-auto: none`.
   - `ModularityTests` đang đỏ (`KI-04`) do module `offline` chọc trực tiếp vào repository/entity/DTO nội bộ của `assessment` và `user`.
   - Hai exception handler (`shared.error.ApiExceptionHandler` và `pkg.exception.GlobalExceptionHandler`) chưa đồng bộ.

---

## 2. Các quyết định kiến trúc đã chốt (`D1 – D16`)

| Mã | Chủ đề | Quyết định đã chốt |
|---|---|---|
| **D1** | Nhánh tích hợp | Làm trực tiếp trên nhánh `feat/fix-backend` (gốc từ `af507f1`). Không push thẳng lên `main`. |
| **D2** | Số thứ tự Flyway | Gán `V7` … `V15` (xem bảng mục 3). Flyway cho phép khoảng trống số phiên bản; cần đối chiếu lịch sử Flyway thực tế trước khi merge sang nhánh khác. |
| **D3** | Quyền chấm bài | Trợ giảng (`INSTRUCTOR`) chỉ được chấm bài khi có cờ `can_grade`; chỉ chủ khóa (`COURSE_ADMIN`) được soạn đề và publish đề (không còn bước công bố điểm, xem D5). |
| **D4** | `earned_points` | Đổi cột `attempt_answers.earned_points` sang `NULL`-able (`NULL` = câu chưa chấm). |
| **D5** | `publish-grades` (đã bỏ) | **Thay đổi theo quyết định của chủ dự án ngày 21/12/2026:** bỏ hẳn tính năng công bố điểm (endpoint `POST /assessments/{id}/publish-grades`, quyền `assessment:grades:publish`, migration V23). Học viên xem điểm ngay khi attempt rời `IN_PROGRESS` ở mọi chế độ; attempt có essay chưa chấm giữ `SUBMITTED` và hiện điểm từng phần; đề `GRADED` luôn ẩn đáp án đúng, đề `PRACTICE` hiện đáp án. Job hết hạn áp dụng cho mọi đề. Cột `assessments.grades_published` giữ lại nhưng không còn dùng. Nội dung gốc của D5 (chỉ `COURSE_ADMIN`, tự nộp attempt đang mở, từ chối khi còn attempt `SUBMITTED`) không còn hiệu lực. |
| **D6** | Thu hồi JWT tức thì | Thêm `users.auth_version` + claim `ver` trong JWT; `AccountStateFilter` tra 1 dòng PK mỗi request có Bearer token (không cache); role vẫn đọc từ JWT. |
| **D7** | Mail reset mật khẩu | Giữ stub nhưng **tuyệt đối không log raw reset token** ở bất kỳ mức log nào; chỉ gửi sau khi transaction commit; lỗi gửi mail vẫn trả `202`. |
| **D8** | Admin ẩn vs Owner ẩn | Thêm cờ `courses.hidden_by_admin`; chủ khóa không được tự khôi phục khóa đã bị Admin ẩn (`409 COURSE_HIDDEN_BY_ADMIN`). |
| **D9** | Offline practice | Giữ tính năng luyện tập offline; server không coi `score` client gửi là điểm chính thức, chỉ ghi lịch sử luyện tập có `local_attempt_id` chống trùng. |
| **D10** | Accessibility | Last-write-wins (không thêm `expectedRevision`), không thêm theme `SYSTEM`. |
| **D11** | Kiểm thử Database | Mọi ràng buộc khóa, unique constraint, transaction và migration phải được chứng minh trên **PostgreSQL 17 thật** (bật tự động khi đặt `DB_URL`). Test đồng thời dùng `CountDownLatch`/`CyclicBarrier` (`ConcurrentRunner`), không dùng `Thread.sleep`. |
| **D12** | Ngôn ngữ & Quy ước | Code, comment, migration, tên test, thông báo lỗi API viết bằng **tiếng Anh**. Truyền ID qua biên module, không tạo FK/JPA association xuyên module. |
| **D13** | Role 2 phạm vi | Phạm vi nền tảng (`PLATFORM`): `ACCOUNT` (ngầm định cho mọi tài khoản active đã xác thực), `ADMIN`. Phạm vi khóa học (`COURSE`): `COURSE_ADMIN` (người tạo khóa), `INSTRUCTOR` (trợ giảng/TA), `STUDENT` (học viên enrolled). |
| **D14** | Ma trận Role–Permission | Lưu tập trung ở 3 bảng `roles`, `permissions`, `role_permissions` (`V8`), nạp vào `RolePermissionRegistry` lúc khởi động (nếu lệch với enum Java thì dừng khởi động ngay). |
| **D15** | Cờ `can_grade` | Giữ `course_team_members.can_grade` như quyền cấp thêm theo từng TA: quyền hiệu lực = quyền của role ∪ `{assessment:grade nếu can_grade = true}`. |
| **D16** | Nguồn suy dẫn role | Không thêm bảng gán role cho user: `COURSE_ADMIN` = `courses.instructor_id`; `INSTRUCTOR` = `course_team_members`; `STUDENT` = enrolment `ACTIVE`/`COMPLETED`. |

---

## 3. Ma trận Phân quyền RBAC (`R0` — Migration `V8`)

### 3.1. Bảng ánh xạ Role → Permission mặc định
- **`ACCOUNT` (`PLATFORM`):** `course:create`, `enrolment:self`
- **`ADMIN` (`PLATFORM`):** `category:manage`, `course:moderate` *(tài khoản `ADMIN` cũng đồng thời là `ACCOUNT`)*
- **`COURSE_ADMIN` (`COURSE`):** `course:update`, `course:content:update`, `course:visibility`, `course:team:manage`, `course:learners:read`, `assessment:create`, `assessment:update`, `assessment:publish`, `assessment:grade` (quyền `assessment:grades:publish` đã bị V23 xóa ngày 21/12/2026)
- **`INSTRUCTOR` (`COURSE`):** Không có dòng cố định trong bảng `role_permissions`; được `AccessPolicy` cấp `assessment:grade` khi `CourseRoles.canGrade() == true`
- **`STUDENT` (`COURSE`):** `learning:study`, `assessment:take`

> **Ràng buộc quan trọng (`S1`):** `CourseApi.canManageCourse` hiện ủy quyền cho `Permission.COURSE_UPDATE` và đang được module `Interaction` dùng cho thông báo, nhắc deadline và kiểm duyệt bình luận. Không cấp `course:update` cho `INSTRUCTOR` trừ khi muốn trao luôn các quyền quản lý đó (hoặc tách permission riêng cho Interaction trước).

### 3.2. Ánh xạ Endpoint → Permission (Course, Learning, Assessment)

| Endpoint | Permission / Quy tắc | Role hợp lệ |
|---|---|---|
| `GET /courses`, `GET /courses/{slug}`, `GET /categories` | Public (không cần token; nếu gửi token sai/cũ vẫn trả `401`) | Guest / Mọi người |
| `POST /instructor/courses`, `GET /instructor/courses` | `@PreAuthorize("hasAuthority('course:create')")` | `ACCOUNT` |
| `GET` / `PATCH /instructor/courses/{id}` | `course:update` | `COURSE_ADMIN` |
| `PATCH /instructor/courses/{id}/visibility` | `course:visibility` | `COURSE_ADMIN` |
| Mọi `.../sections...`, `.../lessons...` (GET, POST, PATCH, DELETE, PUT order) | `course:content:update` | `COURSE_ADMIN` |
| Mọi `.../team...` (GET, POST, PATCH, DELETE) | `course:team:manage` | `COURSE_ADMIN` |
| `POST /categories/add`, `PATCH /categories/{id}/visibility`, `GET /admin/categories` | `@PreAuthorize("hasAuthority('category:manage')")` | `ADMIN` |
| `PATCH /admin/courses/{id}/visibility` | `@PreAuthorize("hasAuthority('course:moderate')")` | `ADMIN` |
| `GET /learning/my-courses`, `GET /learning/courses/{id}/enrolment` | Dữ liệu của chính caller | `ACCOUNT` |
| `POST` / `DELETE /learning/courses/{id}/enrolment` | `@PreAuthorize("hasAuthority('enrolment:self')")` | `ACCOUNT` |
| `outline`, `lessons/{id}`, `position`, `complete`, `resume`, `progress`, `POST /learning/sync` | `learning:study` | `STUDENT` của khóa |
| `GET /learning/courses/{id}/learners` | `course:learners:read` *(lưu ý kiểm tra hành vi TA ở test hiện có)* | `COURSE_ADMIN` |
| `POST /courses/{id}/assessments` | `assessment:create` | `COURSE_ADMIN` |
| `POST .../questions` (+ PATCH/DELETE câu hỏi, PATCH đề, GET authoring nếu làm ở P7) | `assessment:update` | `COURSE_ADMIN` |
| `POST /assessments/{id}/publish` | `assessment:publish` | `COURSE_ADMIN` |
| `POST /assessments/{id}/attempts`, `POST /attempts/{id}/submit`, `GET /attempts/{id}/result`, `GET /attempts/{id}` | `assessment:take` + kiểm chủ sở hữu attempt | `STUDENT` |
| `PUT /attempts/{id}/grade`, `GET /assessments/{id}/attempts`, `GET /attempts/{id}/grading` | `assessment:grade` | `COURSE_ADMIN`, `INSTRUCTOR` (`can_grade=true`) |
| `GET /courses/{id}/assessments` | `assessment:update` hoặc `assessment:grade` thấy cả `DRAFT`; còn lại cần `assessment:take` và chỉ thấy `PUBLISHED` | Lọc theo quyền |

---

## 4. Đặc tả chi tiết từng Gói PR (`P0` → `P11`)

### P0 — Hạ tầng chung (`V7`) *(Đã hoàn thành)*
- Tạo bảng `event_publication` chuẩn theo schema PostgreSQL của `spring-modulith-events-jpa`.
- Mở rộng `shared.error.ApiExceptionHandler` phủ đủ `learning`, `admin`, `course`, `interaction`, `assessment`, `offline`, `accessibility`; chuyển `assessment` và `offline` sang dùng `shared.error.ApiException`.
- Cung cấp `PostgresIntegrationTest` và `ConcurrentRunner` trong `src/test/.../support/`.

### R0 — Lõi RBAC (`V8`) *(Đã hoàn thành)*
- Tạo bảng `roles`, `permissions`, `role_permissions` và seed 5 roles + 16 permissions + 16 grants.
- Gói `shared.security.rbac`: `Permission`, `RoleCode`, `RbacScope`, `CourseRoles`, `RolePermissionRegistry`, `AccessPolicy`, `JwtPermissionAuthoritiesConverter`, `RbacConfiguration`.
- `CourseApi.courseRolesOf(courseId, userId)` + cài đặt lại `canManageCourse`, `canGrade`, `isCourseTeamMember` thông qua `AccessPolicy`.

### P1 — Assessment: Áp RBAC *(Chưa làm)*
- Controller truyền `UUID.fromString(jwt.getSubject())` xuống mọi hàm service của Assessment.
- Service tra `courseId` của đề thi, kết hợp `CourseApi.courseRolesOf(courseId, userId)` + `(learningApi.isEnrolled(userId, courseId) ? Set.of(RoleCode.STUDENT) : Set.of())` rồi kiểm `AccessPolicy` theo bảng mục 3.2.
- Ở `POST /courses/{courseId}/assessments`: kiểm khóa học tồn tại, `lessonId` (nếu gửi) phải thuộc đúng khóa học đó (`CourseApi.findLessons`), validate `@Positive` cho `timeLimitMinutes` và `maxAttempts`.
- Ở `POST .../questions`: không trả đáp án đúng cho caller không có quyền soạn đề.
- **Test bắt buộc:** tái hiện đúng lỗ hổng cũ — học viên enrolled gọi `PUT /attempts/{id}/grade` phải bị chặn `403` (endpoint `publish-grades` đã bỏ theo D5).

### P2 — Course Lifecycle, Optimistic Locking & RBAC (`V9`) *(Đã xong Bước 1–4, còn Bước 5, 7 & RBAC)*
**Hợp đồng đã chốt của Module Course:**
1. **Public access *(Đã xong)*:** Mở đúng GET `/api/v1/courses`, `/api/v1/courses/{slug}`, `/api/v1/categories`. Không mở wildcard `/courses/**`. Token sai/cũ/thu hồi gửi vào route public vẫn nhận `401`.
2. **Category lifecycle *(Đã xong)*:** Bỏ hẳn hard-delete (`DELETE /api/v1/categories/{id}`); thêm `GET /api/v1/admin/categories` (hỗ trợ filter `visibility` và phân trang). Category `PRIVATE` không xuất hiện ở filter công khai và không được gán mới cho khóa học; khóa học đang dùng category `PRIVATE` vẫn giữ nguyên được khi PATCH metadata không đổi sang category khác.
3. **Slug & lỗi DB *(Đã xong)*:** Giữ sinh suffix `-2`, `-3`...; flush trong khối `try` và chỉ dịch vi phạm constraint `uk_courses_slug` / `uk_categories_slug` thành `409 SLUG_CONFLICT` (không tự retry trong transaction đã lỗi).
4. **Version & Điều phối khóa (`V9`) *(Đã xong)*:** Thêm `@Version` (`version BIGINT NOT NULL DEFAULT 0`) và `hidden_by_admin BOOLEAN NOT NULL DEFAULT FALSE` cho bảng `courses`. Course response trả thêm `version`. `PATCH /api/v1/instructor/courses/{courseId}` và `PATCH .../visibility` bắt buộc gửi `expectedVersion` (thiếu → `400`, cũ → `409 COURSE_VERSION_CONFLICT`). Chủ khóa gọi đổi visibility khi `hidden_by_admin = true` nhận `409 COURSE_HIDDEN_BY_ADMIN`. Thứ tự lấy khóa thống nhất: **`Course (FOR UPDATE) → Section → Lesson`** và **`Course (FOR UPDATE) → Category (FOR SHARE)`** (đổi visibility category dùng `Category FOR UPDATE`).
5. **PATCH lesson & Khóa nội dung sau DRAFT *(CẦN LÀM TIẾP)*:**
   - Khi khóa học ở `PUBLISHED` hoặc `HIDDEN` (không có đường quay về `DRAFT`), mọi thao tác thêm/xóa/reorder chương–bài (`SectionService`, `LessonService`) hoặc sửa material/duration của bài học phải lấy khóa ghi hàng `Course` trước và từ chối với **`409 COURSE_CONTENT_LOCKED`**.
   - `PATCH` lesson giữ nguyên `contentType`, nhận thêm `contentUrl` và `content`: trường `null`/thiếu thì giữ nguyên giá trị cũ, chuỗi rỗng/chỉ khoảng trắng thì xóa về `null`, sau đó validate toàn bộ trạng thái cuối của bài học:
     - Material URL chỉ chấp nhận URL tuyệt đối `http` hoặc `https` có `host` hợp lệ (không gọi mạng fetch URL).
     - `VIDEO`: bắt buộc có `contentUrl` hợp lệ và `durationSeconds > 0`.
     - `TEXT`: bắt buộc có `content` không rỗng.
     - `DOCUMENT` / `SLIDES`: bắt buộc có `contentUrl` hợp lệ.
6. **Publish & Moderation *(Phần owner đã xong ở P2; phần admin làm ở P9)*:** Owner publish giữ điều kiện có ít nhất 1 section và 1 lesson có học liệu hợp lệ.
7. **Course Team & RBAC *(CẦN LÀM TIẾP)*:**
   - Trong `CourseTeamService`: lấy khóa ghi hàng `Course` (`FOR UPDATE`) trước khi kiểm `countByCourseId >= maxMembers` và thêm TA để 2 request đồng thời khi còn 1 chỗ không vượt giới hạn; kiểm tra tài khoản mục tiêu tồn tại và active qua `UserApi.isActive(userId)`.
   - Áp RBAC cho toàn bộ Course: đổi kiểm owner trực tiếp trong `CourseAccess` sang kiểm `AccessPolicy` theo từng `Permission` (`COURSE_UPDATE`, `COURSE_CONTENT_UPDATE`, `COURSE_VISIBILITY`, `COURSE_TEAM_MANAGE`); gắn `@PreAuthorize("hasAuthority('course:create')")` ở tạo/liệt kê khóa của giảng viên và `@PreAuthorize("hasAuthority('category:manage')")` ở quản lý danh mục (bỏ `currentUser.requireAdmin`).

### P3a & P3b — Account & Security (`V10`) *(Đã hoàn thành toàn bộ code & test)*
- `UserApi` (`isActive`, `activeUserIds`) + 3 route GET public.
- `V10`: `users.auth_version`, claim `ver` trong JWT, `AccountStateFilter` kiểm tra mỗi request xác thực (`401 TOKEN_REVOKED` / `401 ACCOUNT_LOCKED`), tăng `auth_version` nguyên tử khi đổi mật khẩu, đặt lại mật khẩu và khóa tài khoản.
- Nối `JwtPermissionAuthoritiesConverter` vào `SecurityConfig`; cấu hình hóa `app.cors.allowed-origins`.
- `POST /auth/forgot-password`: vô hiệu các reset token cũ chưa dùng của tài khoản, gửi mail sau khi transaction commit qua `TransactionSynchronizationManager`, không log raw reset token, lỗi SMTP vẫn trả `202`.
- `RateLimitFilter`: giới hạn 5 lần/phút/IP độc lập cho `/login`, `/register`, `/forgot-password`, `/reset-password` kèm dọn bucket quá hạn (`IDLE_TTL`).
- `pkg.exception.GlobalExceptionHandler`: map `OptimisticLockingFailureException` & `DataIntegrityViolationException` → `409 CONCURRENT_UPDATE`.

### P4 — Learning Sync Receipt (`V11`) & RBAC Learning *(Đã xong OFF-01 V11, còn áp RBAC Learning)*
- **Đã xong:** Migration `V11` đổi PK `sync_operations` thành `(user_id, operation_id)` và thêm `payload_digest CHAR(64)` (nullable cho dữ liệu cũ). `SyncPayloadDigest` băm SHA-256 trên `type|courseId|lessonId|recordedAt|positionSeconds|positionPercent`. Phân loại chuẩn AC1–AC6 (`DUPLICATE` giữ outcome gốc, `REJECTED`/`OPERATION_ID_REUSED` khi đổi payload, receipt cũ `NULL` digest trả `DUPLICATE` bảo thủ không apply lại, tài khoản khác dùng cùng UUID hoàn toàn độc lập).
- **Cần làm tiếp (RBAC Learning):**
  - `LearningContextLoader.loadForLearner`: xác nhận quyền qua `AccessPolicy` với `RoleCode.STUDENT` và `Permission.LEARNING_STUDY`.
  - `EnrolmentController`: gắn `@PreAuthorize("hasAuthority('enrolment:self')")` cho `POST` và `DELETE /learning/courses/{courseId}/enrolment`.
  - `CourseLearnersService`: kiểm quyền qua `CourseApi.courseRolesOf` + `AccessPolicy` (`Permission.COURSE_LEARNERS_READ`; đối chiếu test hiện có của `CourseLearnersServiceTest` về quyền của TA để cập nhật nhất quán).

### P5 — Learning Atomic Apply + Receipt (`OFF-02`) *(Chưa làm)*
- Tạo bean riêng `SyncOperationExecutor` (tránh self-invocation mất proxy `@Transactional`):
  - `applyAndRecord(...)` chạy với `Propagation.REQUIRES_NEW`: gọi `StudyService` (tham gia cùng transaction này) rồi lưu `SyncOperationEntity` thành công vào DB. Nếu sập giữa chừng hoặc trùng khóa đua song song, cả tiến độ học lẫn receipt cùng rollback sạch, không phát lặp sự kiện `LessonCompleted`.
  - Khi `StudyService` ném `ApiException` (lỗi nghiệp vụ của item đó), transaction `applyAndRecord` rollback, sau đó gọi hàm `recordRejection(...)` (`REQUIRES_NEW` riêng) để lưu receipt từ chối.
  - Riêng `CONCURRENT_UPDATE` giữ nguyên quy tắc không lưu receipt để thiết bị được phép gửi retry.

### P6 — Assessment Lifecycle & Grading (`V12`) *(Chưa làm)*
- **Migration `V12`:** Thêm `assessment_attempts.deadline_at TIMESTAMPTZ`, `assessment_attempts.version BIGINT NOT NULL DEFAULT 0`, `assessments.version BIGINT NOT NULL DEFAULT 0`; bỏ `NOT NULL` trên `attempt_answers.earned_points` (`D4`).
- `POST /assessments/{id}/questions`: chỉ cho phép khi đề đang `DRAFT` (`409 ASSESSMENT_LOCKED`); đáp án đúng của câu `MCQ` phải nằm trong `optionsJson`; `questionOrder` không trùng; tính lại `totalPoints` trong cùng transaction.
- `POST /assessments/{id}/publish`: kiểm toàn bộ câu hỏi và cấu hình đề hợp lệ; gọi lại khi đã `PUBLISHED` trả về trạng thái hiện tại (idempotent).
- `POST /assessments/{id}/attempts`: khóa hàng `assessments` (`PESSIMISTIC_WRITE` / `SELECT ... FOR UPDATE`) trước khi đếm số lượt đã làm để triệt tiêu race `maxAttempts`; nếu học viên đang có attempt `IN_PROGRESS` thì trả lại attempt đó thay vì mở mới; tính `deadline_at` theo đồng hồ server khi có `timeLimitMinutes`; đề `GRADED` tuyệt đối không trả đáp án đúng.
- `POST /attempts/{id}/submit`: dùng `@Version` (nộp song song trả `409`); từ chối `questionId` lạ hoặc lặp; quá `deadline_at` trả `409 ATTEMPT_EXPIRED`; nộp lại attempt đã nộp trả kết quả hiện có; câu `ESSAY` chưa chấm giữ `earned_points = NULL` và attempt ở trạng thái `SUBMITTED`.
- `PUT /attempts/{id}/grade`: chỉ cho phép chấm câu `ESSAY` thuộc attempt đó (`NOT_AN_ESSAY_QUESTION`); điểm nằm trong `[0, points]`; chỉ chuyển attempt sang `GRADED` khi **mọi** câu `ESSAY` của attempt đã có điểm khác `NULL`; `@Version` chống hai người chấm đè nhau.
- `GET /attempts/{id}/result`: theo `D5` đã sửa ngày 21/12/2026 (điểm và feedback hiện ngay khi attempt đã nộp; đề `GRADED` vẫn ẩn đáp án đúng; `IN_PROGRESS` không lộ gì).

### P7 — Assessment Endpoints mới *(Chưa làm)*
- `GET /courses/{courseId}/assessments`: phân trang, hỗ trợ filter `lessonId`; `COURSE_ADMIN`/TA có quyền thấy `DRAFT` + `PUBLISHED`, học viên enrolled chỉ thấy `PUBLISHED`; không lộ đáp án.
- `GET /attempts/{attemptId}` (chủ attempt): trả đề thi không đáp án, các câu trả lời đã lưu, `deadline_at` và trạng thái để học viên resume sau khi reload trang.
- `GET /assessments/{id}/attempts` & `GET /attempts/{attemptId}/grading` (người có `assessment:grade`): danh sách bài nộp cần chấm (phân trang, filter trạng thái) và chi tiết bài làm để chấm.

### P8 — Offline Practice & Xử lý dứt điểm `ModularityTests` (`V13`) *(Chưa làm)*
- Mở interface công khai `AssessmentApi` tại package gốc `com.project.online_platform.assessment` (`getPracticePackage`, `recordOfflinePractice`).
- Sửa toàn bộ module `offline` để **chỉ** gọi `AssessmentApi`, `UserApi` và `LearningApi` — xóa sạch mọi import `assessment.model/repository/dto` và `user.model/repository`. **Sau bước này `ModularityTests` bắt buộc xanh 100%.**
- `GET /offline/practice-packages/{assessmentId}`: kiểm tra user active (`UserApi.isActive`) và đã enrolled (`LearningApi.isEnrolled`); trả rõ `mode = PRACTICE` và version/updatedAt của đề.
- Migration `V13`: thêm cột `local_attempt_id` và unique constraint/index trên `(student_id, local_attempt_id)`.
- `POST /offline/sync`: giới hạn tối đa 100 items, kiểm enrolment + đề `PUBLISHED`, `score ∈ [0, totalPoints]`, xử lý độc lập từng item trả trạng thái `APPLIED` / `DUPLICATE` / `REJECTED` + `code` (không để 1 item lỗi làm rollback cả batch, và không coi điểm practice từ client là điểm chính thức theo `D9`).

### P9 — Admin Moderation & Reports (`V15`) *(Chưa làm)*
- `PATCH /admin/courses/{id}/visibility`: gắn `@PreAuthorize("hasAuthority('course:moderate')")`. Chỉ cho phép ẩn khóa đang `PUBLISHED` (đặt `hidden_by_admin = true`); chỉ cho phép khôi phục từ `HIDDEN` về `PUBLISHED` khi khóa vẫn thỏa điều kiện publish (đặt `hidden_by_admin = false`); tuyệt đối không cho `DRAFT → HIDDEN → PUBLISHED`. Gọi lặp cùng trạng thái là no-op, không ghi audit/event lặp.
- `PATCH /admin/users/{id}/status`: đi qua `AccountAdministration.changeStatus` (đã tự động thu hồi refresh token và tăng `auth_version` khi khóa); giữ nguyên guard cấm tự khóa chính mình hoặc khóa `ADMIN` khác.
- `GET /admin/users`: viết integration test PostgreSQL kiểm 4 trường hợp (không filter, `q` rỗng, chỉ `status`, `q` chứa ký tự đặc biệt `%` / `_`).
- `POST /admin/reports/{id}/resolution` & `POST /comments/{id}/reports` (`V15`): thêm `@Version` vào `ContentReportEntity` để 2 admin xử lý cùng lúc nhận `409`; thêm partial unique index trên bảng `content_reports` chặn cùng một user tạo 2 báo cáo `OPEN` trùng cho cùng một comment (dịch lỗi unique sang `409` rõ ràng).

### P10 — Interaction (`V14`) *(Đã hoàn thành toàn bộ code & test)*
- `V14`: thêm `deadline_reminders.claimed_at`, dọn dữ liệu trùng cũ và tạo partial unique index `uk_notifications_deadline_reminder` trên `(user_id, reference_id) WHERE type = 'DEADLINE_REMINDER'`, thêm `notifications.dedup_key` + unique index `uk_notifications_dedup_key`.
- `DeadlineReminderService`: claim nguyên tử bằng `FOR UPDATE SKIP LOCKED`, mỗi reminder chạy một transaction `REQUIRES_NEW` riêng, thu hồi claim treo sau 15 phút, chèn thông báo bằng `ON CONFLICT DO NOTHING`.
- `EnrolmentRecipients` + `AnnouncementService`: lọc bỏ user bị khóa/xóa qua `UserApi.activeUserIds`, gom batch JDBC insert (`hibernate.jdbc.batch_size = 50`).
- `DiscussionService.edit`: bắt buộc người sửa vẫn còn là participant hợp lệ của khóa học chưa bị ẩn (`requireWritableParticipant`).

### P11 — Accessibility *(Chưa làm)*
- `GET /me/preferences`: nếu chưa có dòng trong `user_preferences`, trả ngay cấu hình mặc định từ bộ nhớ mà **không thực hiện `INSERT`** (loại bỏ hoàn toàn race `500` ở 2 request đầu tiên).
- `PUT /me/preferences`: đổi các trường nguyên thủy (`int`, `boolean`) trong request DTO sang kiểu wrapper (`Integer`, `Boolean`) kèm `@NotNull` để request thiếu trường trả `400 VALIDATION_ERROR`; lưu xuống PostgreSQL bằng một câu `INSERT INTO user_preferences ... ON CONFLICT (user_id) DO UPDATE SET ..., revision = user_preferences.revision + 1 RETURNING ...`.
- Gom giá trị mặc định về một hằng số dùng chung duy nhất giữa `GET`, `POST /me/preferences/reset` và entity (khớp đúng migration `V5`).

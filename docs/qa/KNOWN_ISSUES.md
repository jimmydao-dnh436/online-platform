# Known Issues - Một số vấn đề cần xem xét

## ✅ Đã check chờ kiểm lại

| ID | Lỗi | Đã sửa thế nào |
|---|---|---|
| KI-01 | `GET /courses`, `POST /instructor/courses` trả 500 (cột `sub_title`) | Thêm `@Column(name = "sub_title")` vào `Course.java` |
| KI-02 | `POST /categories/add` trả 409 | Bỏ dòng `newCategory.id = UUID.randomUUID()` trong `CategoryEntity.of()` |
| KI-08 | Nút "Go to Log In" trỏ `/auth/signin` | Đổi thành `/auth/login` (`Register.tsx:72`) |
| KI-10b | Form lỗi thiếu `role="alert"` | Thêm `role="alert"` ở `LogIn.tsx`, `Register.tsx` |
| KI-10d | `/auth/login` thiếu `<main>` (Lighthouse 97) | Bọc nội dung trong `<main>` |
| KI-11a | Trùng Flyway V3/V4 | Đổi thành `V5__create_user_preferences.sql`, `V6__create_assessment_tables.sql` |
| KI-11b | `pom.xml` trùng `flyway-database-postgresql` | Xóa block trùng |

> Lưu ý KI-11a: ai đã chạy DB bằng tên cũ sẽ lỗi Flyway, cần `docker compose down -v` rồi dựng lại DB.

## ❌ Các lỗi cần sửa

| ID | Mức | Owner | Lỗi | hướng sửa |
|---|---|---|---|---|
| KI-03 | Critical | Phú | `GET /admin/users` không có `q`/`status` trả 500 (`lower(:pattern)` khi null) | |
| KI-04 | High | Hạnh | `ModularityTests` lỗi: module `offline` dùng thẳng `UserRepository`, `AssessmentRepository`, `AssessmentResponse` của module khác | Module `user`/`assessment` mở API công khai nhỏ (vd. `isLocked(userId)`, `getType(assessmentId)`), `offline` chỉ gọi API đó |
| KI-05 | High | Hạnh / Phú | `AssessmentAuthoringService`, `AssessmentExecutionService` không kiểm quyền Instructor/TA (`canGrade`); `startAttempt` không kiểm tra đã enrol | Thêm kiểm tra Course Team qua `CourseAccess` trước khi tạo/chấm/công bố; kiểm tra enrolment trước `startAttempt`; trả 403. Sửa kèm test |
| KI-06 | High | Phúc / Nhân / Phú | Frontend chưa có: Catalog, tạo/publish Course, Learning Player, Assessment, PWA/IndexedDB, Preferences UI; Admin còn mock/placeholder ||
| KI-07 | Medium | Minh | `course-api.md` ghi `GET /courses/**` public nhưng Guest bị 401 | Nhóm quyết định: mở `permitAll()` cho `GET /courses/**`, `GET /categories` (chỉ GET), hoặc sửa tài liệu thành "cần đăng nhập" |
| KI-09 | Medium | Nhân | Tràn ngang 101px ở `/` (375px, `Navbar.tsx`) và 142px ở `/admin` (zoom 200%, `AdminHome.tsx`) | `AdminHome`: `mx-20` → `px-4 md:mx-20`. `Navbar`: thêm `flex-wrap` hoặc menu thu gọn. Mục tiêu: tràn ngang = 0px |
| KI-10a | Medium | Phú | `font_scale` trong DB chỉ 80–150, `fontScale=200` bị 400 | Nhóm chốt: dùng browser zoom (giữ nguyên) hay cỡ chữ trong app (nâng CHECK lên 200 bằng migration mới) |
| KI-10c | Medium | Nhân | Dropdown `Navbar` không đóng bằng `Esc` | Thêm `onKeyDown` bắt `Escape`, đóng dropdown, trả focus về nút mở |

## Việc tiếp theo

- Chạy lại Playwright sau khi KI-01/02 được xác nhận: các test 1C, 02, 03 sẽ chạy tiếp được, có thể lộ lỗi mới (nhất là KI-05).
- Ghi kết quả chạy lại: KI-01 `<PASS/FAIL>`, KI-02 `<PASS/FAIL>`, KI-08 `<PASS/FAIL>`, Lighthouse `/auth/login` `<điểm mới>`.
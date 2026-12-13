# Interaction module bao gồm các luồng chính:
* 1. Xem (list) các comment theo lesson với cấu trúc các comment root và reply của comment root;
    Đăng comment mới, hoặc reply một comment có sẵn
* 2. Chỉnh sửa, xóa hoặc report một comment
* 3. Xem các thông báo (Notification) trong web/app có thể ở mục icon chuông thông báo (bao gồm course announcement, deadline reminder và các thông báo các liên quan đến việc đã tham gia, hoàn thành khóa học hoặc rời kiểu vậy, mà chắc bỏ bớt ra cho đơn giản)
* 4. Xem thông báo của khóa học (Course Announcement) trong trang của khóa học
* 5. Tạo Course Announcement, Deadline reminder bởi giảng viên

# Chi tiết các luồng
## Xem các comment: `GET /api/v1/lessons/{lessonId}/discussion`
## Đăng một comment hoặc reply một comment: `POST /api/v1/lessons/{lessonId}/discussion`

## Chỉnh sửa một comment: `PATCH /comments/{commentId}`
## Xóa một comment: `DELETE /comments/{commentId}`
## Report một comment: `POST /comments/{commentId}/reports`

## Xem các thông báo trên web: `GET /notifications`
## Xem số lượng các thông báo unread: `GET /notifications/unread-count`
## Đánh dấu một thông báo đã read: `PATCH /notifications/{notificationId}/read`
## Đánh dấu tất cả thông báo đã read: `PATCH /notifications/read-all`

## Xem thông báo của khóa học (Course Announcement): `GET /courses/{courseId}/announcements`

## Giảng viên tạo Course Announcement: `POST /instructor/courses/{courseId}/announcements`
## Giảng viên tạo Deadline Reminder: `POST /instructor/courses/{courseId}/deadline-reminders`


# Các thông báo của Notification được hardcode vào chứ không tách ra một nơi để config riêng (trong file NotifationService)
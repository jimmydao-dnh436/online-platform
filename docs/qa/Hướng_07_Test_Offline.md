# Tổng hợp Kết quả Hướng 7 (Offline-First & Accessibility)

Hướng 7 của dự án tập trung vào **học tập ngoại tuyến an toàn (Offline-First)** và **khả năng tiếp cận (Accessibility / WCAG 2.1 AA)**. Dưới đây là kết quả đối chiếu từ kiểm thử thực tế trên nhánh `feat/docs-qa-testing`:

## 1. Tổng hợp trạng thái triển khai & kiểm thử

| Hạng mục Hướng 7 | Yêu cầu / Cơ chế | Backend | Frontend (PWA/UI) | Kết quả kiểm thử & Bằng chứng |
|---|---|---|---|---|
| **Offline Progress Queue & Idempotency** | Hàng đợi thao tác (`SAVE_POSITION`, `COMPLETE_LESSON`), `operationId` duy nhất chống trùng khi mất ACK (`BR-OFF-02`, `FR-OFF-12`) | **Đạt** (`SyncController`, `OfflineSyncService`, bảng `sync_operations`) | **Chưa tích hợp UI/IndexedDB** trên nhánh `frontend` | Unit tests (`OfflineSyncServiceTest`) & demo script (`demo/run-demo.ps1`) PASS (`APPLIED`, `IGNORED`, `DUPLICATE`); E2E bị chặn tạo course mới do **KI-01** |
| **Offline Assessment Guard** | Chỉ cho tải và đồng bộ đề `PRACTICE`; chặn tải/nộp đề `GRADED` offline; chặn tài khoản `LOCKED` | **Đạt** (`OfflineSyncController`, `OfflineGuardService`) | **Chưa có UI** | Đã đo thực tế bằng `nfr-benchmark.mjs`: `GET /offline/practice-packages/{id}` (20/20 OK, p95 `14.30ms`), `POST /offline/sync` (15/15 OK, p95 `57.33ms`); `OfflineGuardServiceTest` PASS |
| **Token Refresh & Cô lập User khi Offline** | Access token hết hạn (`15m`) refresh trước khi sync; đăng xuất xóa token để không lẫn queue giữa 2 user | **Đạt** (`AuthController` `/refresh`, `/logout`, token rotation) | **Một phần** (`api.ts` có auto refresh khi 401; `logout` xóa `sessionStorage`; chưa có IndexedDB queue theo `userId`) | `AuthFlowIntegrationTest` / `RefreshServiceTest` PASS; Playwright kiểm tra `logout` xóa sạch `sessionStorage` PASS |
| **Preferences API (Cỡ chữ / Theme / High Contrast)** | Lưu/đọc/reset `fontScale`, `theme`, `highContrast` kèm `revision` | **Đạt (giới hạn 80–150)** (`PreferenceController`) | **Chưa nối UI** | Playwright test `04-a11y-responsive` #10 PASS (`GET`/`PUT`/`POST reset` đều `200 OK`; `fontScale=200` trả `400` do **KI-10**) |
| **Keyboard Navigation & Screen Reader** | Thao tác không cần chuột, focus rõ, landmarks, label, `role="alert"` | N/A | **Đạt một phần** | Đăng nhập bằng bàn phím (`Tab`+`Enter`), mở menu Navbar bằng `Enter` PASS; **Chrome Lighthouse Accessibility** đạt **100/100** tại `/` và **97/100** tại `/auth/login` (thiếu `<main>` landmark); còn thiếu `Esc` đóng dropdown và `role="alert"` cho lỗi form (**KI-10**) |
| **Responsive & Cỡ chữ 200%** | Không vỡ/tràn ngang trên Mobile (`375px`), Tablet (`768px`), Desktop (`1280px`) và Zoom `200%` | N/A | **Đạt một phần** | `/auth/login` và `/auth/register` đạt `0px` tràn ngang ở mọi viewport & Zoom 200%; `/` tràn `101px` tại `375px` và `/admin` tràn `142px` tại `200%` (**KI-09**) |

---

## 2. Kết luận Hướng 7
- **Tầng Backend (API & Logic nghiệp vụ Hướng 7):** Đã hoàn thiện phần lớn và chạy ổn định, đạt hiệu năng tốt (p95 các API offline & preferences đều `< 60ms`), ngoại trừ lỗi ranh giới Spring Modulith ở `OfflineGuardService` (**KI-04**).
- **Tầng Frontend (PWA/IndexedDB & UI Accessibility):** Mới hoàn thiện phần khung Auth/Admin cơ bản; các luồng UI cho Offline Sync trên trình duyệt, trang cài đặt Accessibility và sửa overflow Mobile/200% cần Phúc và Nhân hoàn tất tích hợp để nghiệm thu trọn vẹn mức Browser UI.

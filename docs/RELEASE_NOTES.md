# DualWallpaper Rebuild v0.2.0 (Pre-release) — Release Notes

Bản tiền phát hành `v0.2.0` tiếp nối từ `v0.1.0` (fork MIT của [Yanndroid/DualWallpaper](https://github.com/Yanndroid/DualWallpaper)).

## Điểm nổi bật trong v0.2.0

### 1. Tương thích Android 15–16 & Samsung One UI 7–8+
- Nâng cấp **AGP 8.7.3**, **Gradle 8.9**, **`compileSdk 35`**, **`targetSdk 35`** (giữ `minSdk 26` — tương thích Android 8.0 đến Android 16 trên Samsung One UI và các hãng Android khác).
- Bổ sung xử lý `WindowInsets` edge-to-edge riêng cho API 35–36 kèm tự động chỉnh độ tương phản icon thanh trạng thái/điều hướng, không đè nội dung trên màn hình đục lỗ.
- Sửa triệt để lỗi crash nút **"Hình nền và phong cách"** trên One UI 7/8+: chỉ hiển thị liên kết khi `com.samsung.intent.action.WALLPAPER_SETTING` thực sự công khai và không bị khóa quyền hệ thống; tự động ẩn gọn trên One UI 7/8+ và máy ngoài Samsung, không gây crash hay mở nhầm ứng dụng khác.

### 2. Gia cố độ ổn định hình nền & xử lý ảnh
- Chống lỗi phóng to/xoay sai khi đổi ảnh lúc đang xoay ngang (chơi game / xem video) nhờ lấy độ phân giải dọc gốc từ `Display.Mode` vật lý.
- Bổ sung fallback `WallpaperManager.setBitmap()` khi OEM ROM gặp lỗi `setStream()`, cam kết trạng thái nguyên tử và tự thử lại khi nhận `ACTION_USER_UNLOCKED` (Direct Boot).
- Thêm debounce `300ms` chống vòng lặp Material You / Dynamic Color trong `DualWallpaperService`, và thêm lối tắt mở trang cấp quyền `SCHEDULE_EXACT_ALARM` cho chế độ hẹn giờ trên Android 12+.
- Nâng cấp giải mã ảnh lên **`ImageDecoder` (API 28+)** hỗ trợ tốt `HEIC`, `AVIF`, `WebP`, tự xoay EXIF và lọc chặn định dạng không phải ảnh raster (`SVG`, `PDF`, video).
- Ẩn gọn mục `"Sử dụng hình nền hiện tại"` vốn bị hệ thống chặn trên Android 13+.

### 3. Cập nhật qua GitHub Releases & Việt hóa 100%
- Tích hợp `GitHubUpdater` nhẹ cho repo `toilabaothien19-web/DualWallpaper-Rebuild`: tự kiểm tra nền mỗi 12 giờ, hiện badge `N` chuẩn One UI trên nút `(i)`, hỗ trợ chọn nhận Pre-release, xem changelog, bỏ qua phiên bản và mở link tải `.apk` trực tiếp qua trình duyệt an toàn (không xin quyền `REQUEST_INSTALL_PACKAGES`, sạch Play Protect).
- Hoàn thiện **100% bản dịch tiếng Việt** cho toàn bộ màn hình chính, dialog, trình cắt ảnh và thông báo lỗi.
- Dọn file nhị phân cũ khỏi repo, nâng cấp GitHub Actions lên Node 24 (0 warning) và xuất trực tiếp file `.apk` thô trên Releases.

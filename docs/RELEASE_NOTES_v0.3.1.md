# DualWallpaper Rebuild v0.3.1

Bản cập nhật tối ưu độ phản hồi khi hệ điều hành Samsung One UI tự động chuyển Chế độ tối theo lịch biểu và sửa lỗi cập nhật mốc thời gian thừa trong mục Chẩn đoán.

## Thay đổi chính trong v0.3.1
- **Phản hồi tức thì khi đổi Chế độ tối theo lịch (sửa độ trễ ~1 phút lúc 6:00 sáng sau Doze):**
  - Bổ sung cơ chế đối chiếu tức thì `reconcileThemeIfNeeded()` trong `DualWallpaperService` tại 5 điểm kích hoạt: `onConfigurationChanged()`, `ACTION_CONFIGURATION_CHANGED`, `ACTION_SCREEN_ON`, `Engine.onSurfaceCreated()` và `Engine.onVisibilityChanged(true)`.
  - Kết hợp đọc `Configuration` từ `ApplicationContext` với `UiModeManager.getNightMode()` (tôn trọng trường hợp Tiết kiệm pin ghi đè `MODE_NIGHT_NO`) để bắt thay đổi ngay lập tức khi máy vừa thoát Doze.
  - Gỡ bỏ debounce `300ms` và trạng thái bộ nhớ dễ lệch sau khi dùng phím tắt; giữ gộp trùng ngắn `1.5s` để tránh vẽ kép, đồng thời cập nhật song song Màn hình chính (`mRenderExecutor`) và Màn hình khóa (`FLAG_LOCK`).
- **Sửa lỗi nhảy mốc thời gian trong *Kiểm tra hoạt động nền* (Diagnostics):**
  - Bỏ qua thao tác làm mới / ghi log thừa khi mở `MainActivity` nếu Màn hình chính và Màn hình khóa đã khớp chế độ hiện tại và timestamp file ảnh (đồng thời tránh xếp nhầm hàng đợi *Đợi tắt màn hình mới đổi*).
  - Gộp gọn luồng bật lại công tắc tổng / Quick Settings Tile / App Shortcut để không xếp 2 tác vụ áp hình nền nối tiếp nhau.
- **Giữ nguyên 4 quyền tối thiểu sạch Google Play Protect** (`INTERNET`, `SET_WALLPAPER`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`) và tương thích cài đè trực tiếp lên `v0.3.0`.

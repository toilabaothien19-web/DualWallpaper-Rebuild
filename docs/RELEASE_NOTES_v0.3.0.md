# DualWallpaper Rebuild v0.3.0

Bản phát hành ổn định tiếp nối **DualWallpaper** (thuần Java + XML, giao diện Samsung One UI / SESL), tối ưu cho **Android 13–16 & Samsung One UI 7–8+** với bộ quyền tối giản sạch trước **Google Play Protect**.

> **Ghi nhận:** Phát triển lại & duy trì bởi **FadeX**, phát triển từ mã nguồn gốc của **[Yanndroid/DualWallpaper](https://github.com/Yanndroid/DualWallpaper)** (MIT License).

---

## Điểm mới nổi bật trong `v0.3.0`

### 1. Tự động hóa thông minh & Lịch thiên văn
- **Lịch Bình minh / Hoàng hôn (không GPS, không mạng):** Tính giờ mọc/lặn theo công thức thiên văn NOAA chuẩn múi giờ/DST, có 14 thành phố chọn nhanh + nhập tọa độ thủ công + chỉnh lệch `±60` phút và xử lý an toàn vùng cực địa.
- **Tự chuyển bộ Tối khi bật Tiết kiệm pin:** Tự động áp hình nền Tối để tiết kiệm pin OLED khi bật Tiết kiệm pin và quay lại chế độ bình thường khi tắt.
- **Chế độ Chỉ dùng ảnh tĩnh (`static_only_mode`):** Tùy chọn gỡ nhãn `Live` trong *Hình nền và phong cách* của One UI, phù hợp khi kết hợp *Hẹn giờ*, *Bình minh / Hoàng hôn* hoặc *Samsung Modes & Routines*.
- **Đợi tắt màn hình mới đổi (`wait_for_screen_off`):** Trì hoãn chuyển hình nền tự động tới khi màn hình tắt hẳn (+600 ms kiểm tra an toàn) để không gây khựng khi chơi game/xem video, trong khi mọi thao tác tay vẫn áp ngay lập tức.
- **Samsung Modes & Routines & 4 App Shortcuts:** 4 hành động nhanh (**Sáng / Tối**, **Bật / Tắt**, **Bộ Sáng**, **Bộ Tối**) kèm biểu tượng riêng và cơ chế ghi đè tạm thời (`manual_mode_override`) thông minh.
- **Ô Cài đặt nhanh (Quick Settings Tile):** Bật/tắt nhanh đồng bộ trực tiếp với công tắc tổng trên màn hình chính.

### 2. Chỉnh ảnh dựng sẵn (Pre-render) & Máy gập
- **Trình cắt ảnh nâng cấp chuẩn One UI:** Hỗ trợ tỉ lệ **Lấp đầy / Vừa khung (nền Mờ, Đen, Trắng) / Kéo giãn**, lưới căn **Đồng hồ khóa** & **Lưới biểu tượng**, thanh chip 2 hàng gọn gàng không bị cắt chữ.
- **4 Preset hiệu ứng 1 chạm:** *Gốc*, *Dịu nhẹ (30%)*, *Đêm sâu (55% + tương phản & tối góc)*, *Mờ nền khóa (StackBlur thuần Java, không RenderScript)* — dựng sẵn 1 lần khi lưu để đổi hình nền không tốn CPU.
- **Tạo bộ Tối từ bộ Sáng (1 chạm):** Tự dựng nhanh hình nền Tối cho Màn hình chính, Màn hình khóa hoặc cả hai từ bộ ảnh Sáng hiện có.
- **Tối ưu máy gập (Galaxy Z Fold / Z Flip):** Tự tái căn khung sắc nét khi gập/mở và tùy chọn tách khung cắt riêng cho *Màn hình ngoài (Cover)* / *Màn hình trong (Main)*.

### 3. Hoàn thiện trải nghiệm One UI, Sao lưu & Bảo mật
- **Icon đơn sắc (Monochrome / Themed Icon):** Hỗ trợ cả biểu tượng adaptive chuẩn One UI lẫn biểu tượng tròn Android 13+.
- **Sao lưu & Khôi phục `.zip` (SAF, không cần quyền bộ nhớ):** Lưu và phục hồi toàn bộ cấu hình lẫn hình nền với bảo vệ chống Zip Slip và kiểm tra toàn vẹn.
- **Kiểm tra hoạt động nền & Mục hướng dẫn trong app:** Xem trạng thái Pin nền, quyền Báo thức chính xác, lịch sử đổi gần nhất, hộp thoại **Cách hoạt động & Mẹo One UI** và mẹo tránh làm tối kép trên One UI.
- **Cập nhật nhẹ qua GitHub Releases & sạch Play Protect:** Chỉ giữ 4 quyền tối thiểu (`INTERNET`, `SET_WALLPAPER`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`); tương thích **Obtainium**.

---

## Lưu ý khi nâng cấp
- **Nâng cấp từ `v0.2.0` (Release cùng chữ ký):** Cài đè trực tiếp, giữ nguyên toàn bộ cài đặt và 4 hình nền hiện có.
- **Chuyển từ bản thử nghiệm Debug (`-b<số>`) sang Release `v0.3.0`:** Hãy vào **Sao lưu cài đặt (.zip)** (tích *Đính kèm các tệp hình nền đã lưu*) trước, cài `DualWallpaper-v0.3.0.apk`, rồi chọn **Khôi phục bản sao lưu**.
- **Sử dụng với Samsung Modes & Routines khi bật Chỉ dùng ảnh tĩnh:** Tạo **2 lịch trình riêng** (*Chế độ tối Bật → Bộ Tối* và *Chế độ tối Tắt → Bộ Sáng*) vì One UI không tự đảo ngược hành động phím tắt bên thứ ba.

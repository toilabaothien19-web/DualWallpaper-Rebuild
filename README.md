# <img align="left" loading="lazy" src="readme-res/icon_day.png" height="48"/><img align="left" loading="lazy" src="readme-res/icon_night.png" height="48"/> DualWallpaper Rebuild

> **English summary:** A lightweight, modernized continuation of [Yanndroid/DualWallpaper](https://github.com/Yanndroid/DualWallpaper) in pure **Java + XML** with authentic **Samsung One UI (SESL)** design. Automatically switches separate **Light** and **Dark** static wallpapers for **Home** and **Lock** screens on Android 8.0–16 / One UI 7–8+ with near-zero background battery usage, no persistent foreground service, no ads, no root, and minimal Play Protect–clean permissions.

**DualWallpaper Rebuild** là phiên bản phát triển lại, sửa lỗi và hiện đại hóa của ứng dụng [Yanndroid/DualWallpaper](https://github.com/Yanndroid/DualWallpaper) (thuần **Java + XML**, giao diện **Samsung One UI / SESL**). Ứng dụng cho phép thiết lập hình nền **Sáng / Tối** riêng biệt cho **Màn hình chính** và **Màn hình khóa**, tối ưu triệt để cho **Android 13–16 & Samsung One UI 7–8+**, không chạy dịch vụ nền liên tục, không quảng cáo, không cần root và không xin quyền bộ nhớ hay vị trí.

> **Ghi nhận & Bản quyền:** Phát triển lại và duy trì bởi **FadeX**, phát triển tiếp từ mã nguồn gốc của **[Yanndroid](https://github.com/Yanndroid/DualWallpaper)** theo giấy phép **[MIT License](LICENSE)**.

---

## Tính năng nổi bật (`v0.3.0`)

| Nhóm tính năng | Chi tiết |
| :--- | :--- |
| **Chuẩn Android 13–16 & One UI 7–8+** | `compileSdk`/`targetSdk 35`, hỗ trợ Edge-to-Edge, **Icon đơn sắc (Monochrome / Themed Icon)** cho cả launcher vuông/bo góc và hình tròn, đăng ký `BroadcastReceiver` an toàn (`RECEIVER_NOT_EXPORTED`), và giữ **chỉ 4 quyền tối thiểu** sạch trước Google Play Protect. |
| **0 FPS — Không chạy Foreground Service** | Thay dịch vụ nền cố định bằng `DualWallpaperService` (0 FPS, 0% CPU khi nghỉ), loại bỏ hoàn toàn mục hiển thị trong *Ứng dụng đang chạy (Active Apps)* của One UI, đồng thời trích xuất đúng **Bảng màu (Material You)** từ ảnh nền thật. Có thêm tùy chọn **Chỉ dùng ảnh tĩnh** cho ai muốn gỡ nhãn `Live`. |
| **4 hồ sơ hình nền độc lập** | Hỗ trợ riêng **Màn hình chính (Sáng / Tối)** và **Màn hình khóa (Sáng / Tối)** với Ảnh tĩnh (`JPG`, `PNG`, `WebP`, `HEIC`, `AVIF`, tự xoay đúng chiều EXIF), Màu đơn sắc và Màu chuyển sắc; có công tắc **bật/tắt độc lập** Màn hình chính và Màn hình khóa. |
| **Trình cắt ảnh, Preset 1 chạm & Tạo bộ Tối từ bộ Sáng** | Tỉ lệ **Lấp đầy / Vừa khung (nền Mờ, Đen, Trắng) / Kéo giãn**, lưới căn **Đồng hồ khóa** và **Lưới biểu tượng**, **4 Preset hiệu ứng 1 chạm** (*Gốc, Dịu nhẹ 30%, Đêm sâu 55%, Mờ nền khóa*), thanh chỉnh Độ tối / StackBlur thuần Java / Tương phản / Tối góc / Trắng đen (dựng sẵn 1 lần khi lưu) và công cụ **Tạo bộ Tối từ bộ Sáng** chỉ với 1 chạm. |
| **Kích hoạt linh hoạt, không cần GPS** | Hỗ trợ 3 chế độ: **Giao diện thiết bị**, **Theo lịch biểu cố định**, và **Bình minh / Hoàng hôn** (tính thiên văn NOAA thuần toán học offline, 14 thành phố chọn nhanh + nhập tay Vĩ độ/Kinh độ + độ lệch `±60` phút, hỗ trợ DST và an toàn vùng cực địa). |
| **Hành vi mượt mà & Tiết kiệm pin** | **Tự chuyển bộ Tối khi bật Tiết kiệm pin**, **Đợi tắt màn hình mới đổi** (tránh giật khi chơi game/xem video), và **ô Cài đặt nhanh (Quick Settings Tile)** đồng bộ trực tiếp với công tắc tổng. |
| **Samsung Modes & Routines + Phím tắt** | 4 App Shortcuts tĩnh (**Sáng / Tối**, **Bật / Tắt**, **Bộ Sáng**, **Bộ Tối**) với biểu tượng riêng, dùng ngay trong *Chế độ và Lịch trình* của Samsung hoặc khi nhấn giữ biểu tượng ứng dụng. |
| **Photo Picker, Share Sheet & Sao lưu SAF** | Chọn ảnh bằng Android Photo Picker hoặc chia sẻ trực tiếp từ Thư viện/Trình duyệt (không cần quyền bộ nhớ). **Sao lưu / Khôi phục `.zip`** qua SAF không cần quyền bộ nhớ, có bảo vệ chống Zip Slip và kiểm tra toàn vẹn. |
| **Tối ưu máy gập (Z Fold / Z Flip)** | Tự căn lại khung hình sắc nét khi gập/mở và cho phép tách khung cắt riêng **Màn hình ngoài (Cover)** / **Màn hình trong (Main)** (tự ẩn trên máy dạng thanh). |
| **Chẩn đoán nền & Cập nhật GitHub** | Xem nhanh trạng thái Pin nền, quyền Báo thức chính xác và lịch sử lần đổi gần nhất; tự kiểm tra bản phát hành mới trên GitHub Releases (hỗ trợ lọc bản Pre-release). |

---

## Giải thích các tính năng dễ gây thắc mắc (FAQ)

### 1. *Chỉ dùng ảnh tĩnh* vs *Dịch vụ hình nền động* (Nhãn `Live` & Samsung Modes & Routines)
- **Dịch vụ hình nền động (mặc định):** `DualWallpaperService` hoạt động hoàn toàn thụ động (0 FPS, chỉ vẽ đúng 1 khung hình mỗi khi hình nền thay đổi). Trong mục *Cài đặt → Hình nền và phong cách* của máy sẽ hiện nhãn `Live` và ảnh xem trước tối giản, nhưng **ngoài Màn hình chính thực tế vẫn là ảnh tĩnh sắc nét của bạn** kèm bảng màu Material You chuẩn. Đây là cách duy nhất trên Android 13–16 để ứng dụng bắt **tức thì** sự kiện bật/tắt *Chế độ tối* và *Tiết kiệm pin* ngay cả khi đã đóng app.
- **Chỉ dùng ảnh tĩnh (`static_only_mode`):** Gỡ nhãn `Live` và hiển thị ảnh tĩnh trực tiếp trong *Hình nền và phong cách*. Tuy nhiên, trên Android 13–16, khi không gắn dịch vụ hình nền động, hệ điều hành không gửi thông báo đổi *Chế độ tối* tức thì tới app đang đóng — hãy dùng kèm **Theo lịch biểu**, **Bình minh / Hoàng hôn**, hoặc **Samsung Modes & Routines**.
- **Cách kết hợp Samsung Modes & Routines (tạo 2 lịch trình riêng):** One UI thường **không tự đảo ngược** hành động phím tắt của ứng dụng bên thứ ba khi điều kiện kết thúc. Để tự đổi Sáng/Tối khi bật *Chỉ dùng ảnh tĩnh*, hãy tạo **2 lịch trình riêng biệt**:
  1. **Lịch trình 1:** *Nếu* **Chế độ tối → Bật** → *Thì* **Ứng dụng → Mở ứng dụng hoặc thực hiện hành động ứng dụng → DualWallpaper → Bộ Tối**.
  2. **Lịch trình 2:** *Nếu* **Chế độ tối → Tắt** → *Thì* **Ứng dụng → Mở ứng dụng hoặc thực hiện hành động ứng dụng → DualWallpaper → Bộ Sáng**.

### 2. *Đợi tắt màn hình mới đổi* (`wait_for_screen_off`)
- **Chỉ áp dụng cho kích hoạt tự động** (*Giao diện thiết bị*, *Lịch biểu*, *Bình minh / Hoàng hôn*, *Tiết kiệm pin*). Khi màn hình đang sáng, ứng dụng xếp hàng chờ và giữ nguyên hình nền đang hiển thị (không vẽ đè sớm).
- Sau khi màn hình tắt hẳn (`ACTION_SCREEN_OFF`), ứng dụng chờ thêm **600 ms** để chắc chắn bạn không vừa bật lại màn hình rồi mới áp bộ ảnh mới nhất — giúp không bao giờ bị khựng hình khi đang chơi game hoặc xem video.
- **Mọi thao tác thủ công** (bấm 4 phím tắt, nút *Áp dụng lại ngay*, lưu/chỉnh ảnh mới, hoặc bật lại công tắc tổng) **luôn đổi ngay lập tức** và hủy hàng đợi chờ cũ để bạn thấy kết quả ngay.

### 3. 4 App Shortcuts & cơ chế ghi đè tạm thời (`manual_mode_override`)
Nhấn giữ biểu tượng **DualWallpaper** (hoặc gọi từ *Modes & Routines*) để dùng 4 hành động nhanh:
- **Sáng / Tối:** Đảo nhanh giữa bộ Sáng và bộ Tối.
- **Bật / Tắt:** Tạm dừng hoặc bật lại tự động đổi (đồng bộ với công tắc tổng và ô Cài đặt nhanh).
- **Bộ Sáng** / **Bộ Tối:** Ép áp dụng ngay bộ Sáng hoặc bộ Tối bất kể giao diện máy hiện tại.
- **Quy tắc tự quay lại lịch tự động:** Trạng thái ép tay (`manual_mode_override`) sẽ được giữ nguyên xuyên suốt các lần vẽ lại màn hình/xoay ngang/gập mở, và **tự động nhả về chế độ tự động** ngay khi: (a) hệ điều hành thực sự đổi *Chế độ tối*, (b) tới mốc *Hẹn giờ / Bình minh–Hoàng hôn* tiếp theo, (c) đổi trạng thái *Tiết kiệm pin* (khi đang bật tùy chọn đó), hoặc (d) bạn bấm **Áp dụng lại ngay**.

### 4. *Tự chuyển bộ Tối khi bật Tiết kiệm pin* (`power_save_dark_mode`)
- Khi bật tùy chọn này và thiết bị kích hoạt *Tiết kiệm pin*, DualWallpaper tự chuyển sang bộ hình nền Tối để tiết kiệm năng lượng màn hình OLED; khi tắt *Tiết kiệm pin*, ứng dụng tự đồng bộ quay lại chế độ bình thường.
- **Điều kiện hoạt động:** Để tự bắt sự kiện bật/tắt *Tiết kiệm pin* **tức thì** dưới nền, cần để **Dịch vụ hình nền động** hoạt động (không bật *Chỉ dùng ảnh tĩnh*).

### 5. Tránh làm tối kép trên Samsung One UI
- Nếu bạn đã dùng ảnh nền tối hoặc tạo bộ Tối bằng hiệu ứng làm tối của DualWallpaper nhưng thấy hình nền ngoài màn hình bị tối hơn dự kiến, hãy mở **Cài đặt → Hình nền và phong cách** và **tắt** mục **"Làm mờ hình nền khi bật chế độ Tối"** (*Dim wallpaper when Dark mode is on*).
- *Lưu ý về liên kết "Hình nền và phong cách" trong app:* Trên các phiên bản One UI 7/8+ mới, Samsung đã khóa quyền gọi trực tiếp Activity hệ thống của `com.samsung.android.app.dressroom`. DualWallpaper tự kiểm tra quyền công khai và **tự động ẩn nút này** trên các máy bị khóa để tránh lỗi văng ứng dụng hệ thống (*"tiếp tục dừng"*).

### 6. Lịch Bình minh / Hoàng hôn (không GPS), Báo thức chính xác & Pin Không hạn chế
- **Bình minh / Hoàng hôn không cần GPS hay mạng:** Ứng dụng tính trực tiếp bằng phương trình thiên văn **NOAA** từ thành phố bạn chọn hoặc tọa độ Vĩ độ/Kinh độ nhập tay, tự cộng trừ độ lệch `±60` phút và tự cập nhật mỗi ngày (kể cả khi đổi múi giờ / DST).
- **Quyền Báo thức chính xác (`SCHEDULE_EXACT_ALARM`):** **Chỉ cần** khi dùng chế độ *Theo lịch biểu* hoặc *Bình minh / Hoàng hôn* để đổi đúng phút; nếu chỉ dùng *Giao diện thiết bị*, bạn không cần cấp quyền này.
- **Pin: Không hạn chế:** Trên Samsung One UI, nên vào *Kiểm tra hoạt động nền → Cài đặt pin* chọn **Không hạn chế** để hệ điều hành không trì hoãn thời điểm đổi hình nền khi máy ở chế độ ngủ sâu.

### 7. Sao lưu `.zip`, Google Play Protect, chuyển Debug → Release & Obtainium
- **Sao lưu / Khôi phục `.zip`:** Xuất toàn bộ thiết lập (bao gồm lịch Bình minh/Hoàng hôn, Tiết kiệm pin, Chỉ dùng ảnh tĩnh, máy gập) cùng tùy chọn đính kèm các tệp hình nền qua Android SAF — không cần quyền bộ nhớ.
- **An toàn với Google Play Protect:** DualWallpaper Rebuild chỉ khai báo đúng 4 quyền tối thiểu (`INTERNET`, `SET_WALLPAPER`, `RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`) — **tuyệt đối không** dùng `REQUEST_INSTALL_PACKAGES`, quyền bộ nhớ hay quyền vị trí. Khi có bản mới, ứng dụng mở trình duyệt hệ thống để bạn tự tải trực tiếp `.apk` từ GitHub Releases.
- **Chuyển từ bản Debug sang Release:** Bản thử nghiệm Debug có mã gói `.debug` và khóa ký `ci-debug.keystore` khác với bản Release chính thức nên **không thể cài đè lên nhau**. Hãy bấm **Sao lưu cài đặt (.zip)** (tích kèm hình nền) trước, cài bản Release rồi bấm **Khôi phục bản sao lưu** là giữ nguyên 100% thiết lập và hình nền.
- **Cập nhật tự động qua Obtainium:** Hỗ trợ trực tiếp — trong [Obtainium](https://github.com/ImranR98/Obtainium), chỉ cần dán URL `https://github.com/toilabaothien19-web/DualWallpaper-Rebuild`; mỗi bản Release đính kèm trực tiếp file `DualWallpaper-vX.Y.Z.apk` (không nén `.zip`).

---

## Cài đặt

1. Truy cập trang [**Releases**](https://github.com/toilabaothien19-web/DualWallpaper-Rebuild/releases).
2. Tải trực tiếp tệp `DualWallpaper-v0.3.0.apk` mới nhất.
3. Cài đặt trên máy Android 8.0+ / Samsung Galaxy.
4. Chọn ảnh cho chế độ **Sáng** và **Tối**, bật công tắc tổng trên cùng và (nếu dùng chế độ *Giao diện thiết bị*) làm theo gợi ý gắn dịch vụ hình nền **DualWallpaper**.

---

## Ghi nhận & Bản quyền

- **Phát triển lại & duy trì:** **FadeX**
- **Tác giả dự án gốc:** [Yanndroid](https://github.com/Yanndroid/DualWallpaper) ([MIT License](LICENSE))

---

## Tự build từ mã nguồn & Cấu hình ký Release CI

### Yêu cầu môi trường
- **JDK 17**
- **Android SDK 35** (`compileSdk 35`, `minSdk 26`)

### Build cục bộ
```bash
./gradlew clean testDebugUnitTest lintDebug assembleDebug
```
- Bản `debug` được ký cố định bằng [`app/ci-debug.keystore`](app/ci-debug.keystore) để các bản test Debug cài đè lên nhau thuận tiện. Bản `release` **không bao giờ** dùng `ci-debug.keystore` và không gắn hậu tố `-b<số>`.

### Cấu hình 4 GitHub Secrets để xuất Release APK ký cố định
Để `.github/workflows/release.yml` đóng gói và đính kèm trực tiếp **`DualWallpaper-vX.Y.Z.apk`** đã ký vĩnh viễn (tránh xung đột chữ ký về sau khi cập nhật đè), hãy thêm đủ **4 Repository Secrets** tại **Settings → Secrets and variables → Actions**:

| Tên Secret | Mô tả |
| :--- | :--- |
| `KEYSTORE_BASE64` | Nội dung tệp release `.jks` / `.keystore` đã mã hóa Base64 một dòng (`base64 -w 0 release.jks`) |
| `KEYSTORE_PASSWORD` | Mật khẩu của keystore |
| `KEY_ALIAS` | Tên alias của khóa ký |
| `KEY_PASSWORD` | Mật khẩu của khóa ký |

Sau khi nạp đủ 4 secret, push tag `v*` (ví dụ `v0.3.0`) hoặc chạy thủ công workflow **Release DualWallpaper Rebuild APK** trong tab **Actions** (có thể dùng sẵn nội dung trong [`docs/RELEASE_NOTES_v0.3.0.md`](docs/RELEASE_NOTES_v0.3.0.md)).

---

## Ảnh chụp màn hình

<img loading="lazy" src="readme-res/1.png" height="320"/> <img loading="lazy" src="readme-res/2.png" height="320"/> <img loading="lazy" src="readme-res/3.png" height="320"/> <img loading="lazy" src="readme-res/4.png" height="320"/>
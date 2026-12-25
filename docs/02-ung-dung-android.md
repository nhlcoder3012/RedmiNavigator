# Giai đoạn 2–3: Ứng dụng Android – Tài liệu kỹ thuật

Cập nhật: 22/12/2026

## 1. Môi trường build

| Thành phần | Phiên bản | Vị trí |
|---|---|---|
| JDK | Temurin 21.0.13 (portable) | `D:\DevTools\jdk-21.0.13.1+2` |
| Android SDK | cmdline-tools, platform 37.0 + 37.2, build-tools 36/37, platform-tools | `D:\DevTools\android-sdk` |
| Gradle | 9.9.4 (wrapper) | `gradlew.bat` |
| AGP / Kotlin | 9.5.3 / 2.4.21 (AGP 9 có sẵn Kotlin cho module Android) | `gradle/libs.versions.toml` |
| Compose BOM | 2026.12.00 (cần compileSdk ≥ 37.1, đang dùng 37.2) | |
| MapLibre Android | 13.8.0 | |

Toolchain này **không cần quyền admin** và không sửa PATH hay registry. Gỡ bằng cách xóa thư mục `D:\DevTools`.

### Build từ dòng lệnh (PowerShell)

```powershell
$env:JAVA_HOME = "D:\DevTools\jdk-21.0.13.1+2"
$env:ANDROID_HOME = "D:\DevTools\android-sdk"
cd D:\Hoc\RedmiNavigator
.\gradlew.bat test assembleDebug          # unit test + APK debug
# APK: app\build\outputs\apk\debug\app-debug.apk
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

### Cài Android Studio (khuyến nghị, để debug bằng giao diện và dùng emulator)

1. Tải Android Studio bản ổn định mới nhất tại https://developer.android.com/studio rồi cài đặt (nên chọn ổ D: vì ổ C còn khoảng 15 GB).
2. Android Studio đã kèm JDK (JBR 21), không cần cài JDK riêng.
3. Lần đầu mở, ở mục SDK chọn **Custom** và trỏ tới `D:\DevTools\android-sdk` để dùng lại SDK đã cài.
4. File → Open → `D:\Hoc\RedmiNavigator`. Gradle sync sẽ dùng `local.properties` (đã trỏ tới SDK).
5. Muốn chạy trên điện thoại thật: bật *Tùy chọn nhà phát triển* → *Gỡ lỗi USB*, cắm cáp, rồi nhấn Run.

> JDK 7/8 cũ trên máy được giữ nguyên, không bị ảnh hưởng.

## 2. Cấu hình dịch vụ (không hardcode key)

Sao chép `secrets.properties.example` thành `secrets.properties` (đã nằm trong `.gitignore`) rồi điền giá trị:

| Khóa | Ý nghĩa | Bỏ trống thì |
|---|---|---|
| `VIETMAP_API_KEY` | Services key của Vietmap: tìm kiếm và định tuyến | Không tìm kiếm được; vẫn chọn điểm đến bằng cách **nhấn giữ trên bản đồ** |
| `VIETMAP_TILEMAP_KEY` | Tilemap key của Vietmap: style bản đồ | Dùng **OpenFreeMap** (dữ liệu OSM, miễn phí, không cần key) |
| `ROUTING_PROVIDER` | `vietmap` (mặc định) hoặc `valhalla` | |
| `VALHALLA_BASE_URL` | URL máy chủ Valhalla **tự host** | Không tìm đường được khi chọn valhalla |
| `MAP_STYLE_URL` | Ghi đè URL style | |
| `VIETMAP_BASE_URL` | Đổi sang proxy riêng nếu muốn giấu key | |

Có thể thay file bằng biến môi trường `RN_<TÊN_KHÓA>`.

**Lưu ý bảo mật:** giá trị trong BuildConfig được nhúng vào APK nên có thể bị trích xuất. Chấp nhận được cho bản dùng cá nhân. Với bản phát hành công khai, hãy đặt key trên proxy riêng (Vietmap cũng khuyến nghị giữ services key ở backend).

## 3. Kiến trúc module

```
app                  UI Compose, ViewModel, NavigationService (Foreground), NavigationController, AppPreferences
core:model           GeoPoint, Route, Maneuver, LocationFix, TravelMode…   (Kotlin thuần)
core:navigation      NavigationEngine, NavigationSession, RouteGeometry, PolylineCodec, ViText, RouteSimulator (Kotlin thuần)
core:routing         RoutingProvider / PlaceSearchProvider; VietmapProvider, ValhallaProvider; retry HTTP (Kotlin thuần + OkHttp)
core:location        GpsLocationSource (Fused Location Provider)
core:map             NavMap (MapLibre trong Compose): tuyến xanh, tuyến thay thế, mũi tên vị trí, đích
core:notification    NavNotifier: kênh "Đang dẫn đường" và kênh "Cảnh báo rẽ" (rung), chống trùng
core:smartwatch      WatchBridge (interface), WatchProtocol (JSON gọn), WatchStateThrottler, đơn giản hóa tuyến
```

- `core:navigation` **không phụ thuộc** Android, bản đồ hay đồng hồ, nên được unit test trực tiếp trên JVM.
- `core:smartwatch` nhận `NavState` và chỉ gửi khi có thay đổi đáng kể. Hiện dùng `UnavailableWatchBridge`, báo trung thực "Chưa có kênh dữ liệu".
- Muốn đổi nhà cung cấp, chỉ cần thêm một lớp implement `RoutingProvider` hoặc `PlaceSearchProvider`.

## 4. Navigation Engine

| Chức năng | Cách làm | Tham số mặc định |
|---|---|---|
| Snap vị trí lên tuyến | Chiếu vuông góc xuống đoạn gần nhất trong cửa sổ [-60 m, +400 m] quanh vị trí trước. Nếu xa hơn 80 m thì tìm trên toàn tuyến. | |
| Khoảng cách tới điểm rẽ | Dùng quãng đường tích lũy dọc tuyến, không dùng đường chim bay | |
| Mốc cảnh báo | 500 m, 200 m, 50 m, tại điểm rẽ (≤ 20 m). Mỗi mốc chỉ cảnh báo một lần. GPS dao động quanh mốc không gây lặp. Hai cảnh báo của cùng một điểm rẽ cách nhau ít nhất 4 giây. | `NavigationConfig` |
| Không cảnh báo | Cho DEPART và CONTINUE; khi đang nghi lệch tuyến hoặc đã lệch tuyến | |
| Đi sai tuyến | Lệch quá max(35 m, 1,5 × độ chính xác) (tối đa 80 m) trong 3 lần GPS liên tiếp. Bỏ qua lần đo có độ chính xác kém hơn 60 m. | |
| Đi ngược chiều | Hướng di chuyển lệch hơn 135° so với hướng tuyến, tốc độ trên 2,5 m/s, trong 5 lần liên tiếp | |
| Tự tính lại đường | Gọi `RoutingProvider` từ vị trí và hướng hiện tại. Thử 3 lần, chờ 2 s rồi 4 s giữa các lần, và cách lần tính lại trước ít nhất 8 s. | `SessionConfig` |
| Mất GPS | Không nhận được vị trí trong 10 s thì báo `GPS_LOST`, có lại thì tự phục hồi | |
| Đến nơi | Còn 25 m hoặc cách đích ≤ 25 m | |
| Mô phỏng | `RouteSimulator` chạy dọc tuyến ở khoảng 30 km/h, tùy chọn lệch 120 m để thử tính lại đường. Giao diện hiển thị nhãn **MÔ PHỎNG**. | |

Bảng mã `sign` của Vietmap dùng **giả định tương thích GraphHopper** (−2 = trái, 2 = phải, 4 = đến nơi…). Tài liệu Vietmap chỉ có ví dụ 0/2/4, nên **cần đối chiếu với dữ liệu thật** khi có key.

## 5. Chạy nền

- `NavigationService` là Foreground Service loại `location`. Nó vẫn chạy khi tắt màn hình, khóa máy hoặc chuyển sang app khác.
- Thông báo cố định hiển thị hướng rẽ kế tiếp và quãng còn lại, có nút **Kết thúc**.
- Nếu hệ thống thu hồi tiến trình, `START_STICKY` sẽ khởi động lại service, service lấy điểm đến đã lưu và tính lại đường. Android 12+/14+ có thể không cho mở dịch vụ vị trí từ nền; khi đó lần mở app tiếp theo sẽ hiện thẻ **"Tiếp tục dẫn đường"**.
- Chỉ lưu điểm đến và phương tiện, **không lưu lịch sử vị trí**.

## 6. Kết quả kiểm thử

### Đã chạy (22/12/2026)

| Hạng mục | Kết quả |
|---|---|
| `core:navigation`: 20 unit test (engine, session, polyline, văn bản tiếng Việt) | ✅ Đạt |
| `core:routing`: 5 test parse Vietmap/Valhalla (dữ liệu mẫu theo tài liệu, **không phải** phản hồi API thật) | ✅ Đạt |
| `core:smartwatch`: 3 test giao thức và throttling | ✅ Đạt |
| `assembleDebug`: build APK (62 MB do MapLibre có native lib cho 4 kiến trúc CPU) | ✅ Thành công |

Một lỗi đã được unit test phát hiện và sửa: trước khi xác nhận lệch tuyến, engine vẫn phát cảnh báo rẽ trong 1–2 lần đo GPS đầu. Giờ cảnh báo được chặn ngay khi nghi lệch tuyến.

### Chưa kiểm chứng (cần thiết bị hoặc key)

| Hạng mục | Cần gì |
|---|---|
| Chạy app, hiển thị bản đồ MapLibre | Điện thoại hoặc emulator (chưa có thiết bị kết nối) |
| Tìm kiếm và định tuyến xe máy qua Vietmap | `VIETMAP_API_KEY` |
| GPS thật, cảnh báo, rung, chạy nền khi khóa máy | Điện thoại thật, đi ngoài đường |
| Mi Fitness chuyển tiếp thông báo cảnh báo sang Redmi Watch 6 | Điện thoại có Mi Fitness và đồng hồ |
| Khôi phục sau khi tiến trình bị thu hồi | Điện thoại thật |

## 7. Việc tiếp theo

- Chạy thử trên điện thoại thật và sửa lỗi giao diện.
- Đối chiếu mã `sign` của Vietmap với phản hồi thật.
- Lưu yêu thích và lịch sử tìm kiếm (Room).
- Giới hạn ABI (`arm64-v8a`) cho bản release để giảm dung lượng APK.

# Redmi Navigator

Ứng dụng dẫn đường cho điện thoại Android, ưu tiên **xe máy tại Việt Nam**. Mục tiêu là hiển thị bản đồ dẫn đường trên đồng hồ **Xiaomi Redmi Watch 6**.

## Trạng thái (22/12/2026)

| Giai đoạn | Nội dung | Trạng thái |
|---|---|---|
| 1 | Nghiên cứu khả thi | ✅ Xong: [docs/01-nghien-cuu-kha-thi.md](docs/01-nghien-cuu-kha-thi.md) |
| 2 | App Android: bản đồ, tìm kiếm, tìm đường, GPS | 🟡 **Đã build APK, chưa chạy trên thiết bị**: [docs/02-ung-dung-android.md](docs/02-ung-dung-android.md) |
| 3 | Navigation Engine, tính lại đường, Foreground Service | 🟡 **Đã viết, 28 unit test đạt, chưa thử ngoài đường** |
| G0 | Spike Redmi Watch 6 | 🟡 **Đã có prototype `.rpk`, chưa thử trên đồng hồ**: [docs/03-spike-g0-dong-ho.md](docs/03-spike-g0-dong-ho.md) |
| 4 | Tích hợp đồng hồ (bản đồ) | ⏳ Chờ kết quả G0 |
| 5 | Kiểm thử thực tế | ⏳ |

### Chi tiết chức năng

| Chức năng | Code | Build/Test | Đã chạy thực tế |
|---|---|---|---|
| Bản đồ MapLibre toàn màn hình (OpenFreeMap hoặc Vietmap) | ✅ | ✅ build | ❌ chưa |
| Nhấn giữ trên bản đồ để chọn điểm đến | ✅ | ✅ build | ❌ |
| Tìm kiếm địa điểm (Vietmap autocomplete + place) | ✅ | ✅ test parse | ❌ cần `VIETMAP_API_KEY` |
| Định tuyến xe máy (Vietmap `motorcycle` / Valhalla `motor_scooter`), tuyến thay thế | ✅ | ✅ test parse | ❌ cần key/server |
| Tuyến màu xanh, tuyến thay thế màu xám, mũi tên vị trí | ✅ | ✅ build | ❌ |
| GPS thật (Fused Location) | ✅ | ✅ build | ❌ |
| Navigation Engine: khoảng cách tới điểm rẽ, mốc 500/200/50/0 m, chống trùng | ✅ | ✅ unit test | ❌ |
| Phát hiện đi sai tuyến hoặc ngược chiều, tự tính lại đường (retry, cooldown) | ✅ | ✅ unit test | ❌ |
| Foreground Service, thông báo tiếng Việt và rung, nút Kết thúc | ✅ | ✅ build | ❌ |
| Mô phỏng GPS (kể cả lệch tuyến) để thử tại chỗ | ✅ | ✅ build | ❌ |
| Khôi phục hành trình sau khi tiến trình bị thu hồi | ✅ | ✅ build | ❌ |
| Gửi dữ liệu sang đồng hồ (giao thức + throttling) | ✅ lớp giao thức | ✅ unit test | ❌ **chưa có kênh truyền** |
| Bản đồ trên Redmi Watch 6 | ❌ | – | ❌ **chưa kiểm chứng; không đánh dấu hoàn thành** |
| Yêu thích, lịch sử tìm kiếm | ❌ chưa làm | | |

## Cấu trúc

```
app/                 UI Compose, ViewModel, NavigationService, NavigationController
core/model           Kiểu dữ liệu chung
core/navigation      Navigation Engine (Kotlin thuần, có unit test)
core/routing         Vietmap, Valhalla (provider có thể thay đổi)
core/location        GPS
core/map             MapLibre trong Compose
core/notification    Thông báo tiếng Việt và rung
core/smartwatch      Lớp tích hợp đồng hồ (độc lập với engine)
watch-app/           Prototype Vela JS (.rpk) cho Spike G0
docs/                Tài liệu nghiên cứu và kỹ thuật
```

## Build nhanh

```powershell
$env:JAVA_HOME = "D:\DevTools\jdk-21.0.13.1+2"; $env:ANDROID_HOME = "D:\DevTools\android-sdk"
copy secrets.properties.example secrets.properties   # rồi điền key (không commit)
.\gradlew.bat test assembleDebug
# Cài lên điện thoại (bật Gỡ lỗi USB):
& "$env:ANDROID_HOME\platform-tools\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

Xem thêm hướng dẫn cài Android Studio trong [docs/02-ung-dung-android.md](docs/02-ung-dung-android.md).

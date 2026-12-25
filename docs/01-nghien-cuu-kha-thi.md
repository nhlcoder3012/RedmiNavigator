# Redmi Navigator – Giai đoạn 1: Báo cáo nghiên cứu khả thi

Ngày: 22/12/2026 · Phạm vi: khả năng hiển thị bản đồ dẫn đường trên Redmi Watch 6, kiến trúc và kế hoạch phát triển.

Ký hiệu độ tin cậy dùng trong báo cáo:

- **[XÁC MINH]**: có trong tài liệu chính thức của Xiaomi/Google hoặc mã nguồn đã merge.
- **[CỘNG ĐỒNG]**: có bằng chứng từ dự án mã nguồn mở, nhưng chưa thử trên Redmi Watch 6.
- **[CHƯA RÕ]**: không tìm thấy tài liệu, phải kiểm chứng bằng thử nghiệm.

---

## 0. Tóm tắt kết luận

| # | Câu hỏi | Trả lời ngắn | Độ tin cậy |
|---|---|---|---|
| 1 | Redmi Watch 6 có cài được ứng dụng bên thứ ba không? | **Về kỹ thuật thì có**: đồng hồ chạy Xiaomi HyperOS 3 trên nền **Xiaomi Vela**, hỗ trợ ứng dụng **Vela JS (gói `.rpk`)**. Không có kho ứng dụng cho người dùng, và **không cài được APK** vì đây không phải Wear OS. Đường cài chính thức (menu Debug của Mi Fitness) chỉ dành cho đối tác. Đường cộng đồng là Gadgetbridge. | Nền tảng: [XÁC MINH]. Cách cài trên Watch 6: [CỘNG ĐỒNG]/[CHƯA RÕ] |
| 2 | Có tạo được giao diện bản đồ riêng không? | **Có thể, nhưng không có `canvas`.** Vela JS không có component vẽ 2D. Bản đồ phải hiển thị bằng **ảnh PNG/JPG** do điện thoại render sẵn, kết hợp các phần tử `div`/`image` có định vị tuyệt đối (mũi tên, đoạn tuyến). | [XÁC MINH] không có canvas. Ảnh từ file ghi động: [CHƯA RÕ] |
| 3 | Có SDK chính thức không? | **Có**: Xiaomi Vela JS + AIoT-IDE + trình giả lập. Phía Android có "Xiaomi Wear Third-Party App Capability Open Interface" (đi qua Mi Fitness), nhưng tài liệu và quyền dùng phải xin Xiaomi. | [XÁC MINH] |
| 4 | Có truyền dữ liệu Bluetooth tùy chỉnh được không? | **Có, qua tầng ứng dụng**, không phải BLE thô: API `system.interconnect` trên đồng hồ ↔ app Android. Có hai đường: (a) SDK Xiaomi qua Mi Fitness, cần chữ ký khớp và quyền đối tác; (b) Gadgetbridge Intent API `SEND_WATCH_APP_MESSAGE`, đã merge 11/2026 nhưng mới thử trên Smart Band 10. | (a) [XÁC MINH] (b) [CỘNG ĐỒNG] |
| 5 | Có hiển thị bản đồ và tuyến đường trên đồng hồ được không? | **Khả thi có điều kiện.** Ba yếu tố phải được chứng minh bằng thử nghiệm: cài được `.rpk` lên Watch 6, component `image` đọc được file vừa ghi, và băng thông tin nhắn đủ cho cập nhật vài giây một lần. | [CHƯA RÕ] |
| 6 | Phương án khả thi nhất? | **App Android (MapLibre + định tuyến xe máy) + app Vela JS trên đồng hồ.** Bản đồ được render sẵn trên điện thoại thành các tile ảnh dọc tuyến và đẩy một lần lên đồng hồ. Khi đang chạy, chỉ gửi gói trạng thái khoảng 100 byte. Notification qua Mi Fitness là phương án dự phòng luôn có. | – |
| 7 | Giới hạn chính | RAM 32 MB, không canvas, băng thông thấp và chưa có số liệu, chạy nền bị giới hạn, quyền cài `.rpk` chưa chắc chắn, Gadgetbridge và Mi Fitness không chạy song song. Chi tiết ở mục 6. | – |

**Khuyến nghị:** Trước khi đầu tư vào app điện thoại, chạy ngay **"Spike G0" (1–2 tuần)** để trả lời ba câu hỏi [CHƯA RÕ] ở trên trên Watch 6 thật. Song song vẫn làm Giai đoạn 2 và 3, vì chúng không phụ thuộc vào đồng hồ.

---

## 1. Khả năng kỹ thuật thực tế của Redmi Watch 6

### 1.1. Phần cứng (nguồn chính thức Xiaomi)

| Thông số | Giá trị | Nguồn |
|---|---|---|
| Hệ điều hành | Xiaomi HyperOS 3 (nhân Xiaomi Vela, **không phải Wear OS**) | [GSMArena][gsm], [Mi.com overview][mi-ov], [Vela docs][vela-ov] |
| Màn hình | AMOLED vuông 2.07", **432 × 514 px**, 324 PPI, 60 Hz | [Mi.com specs][mi-specs], [FAQ][mi-faq] |
| RAM / ROM | **RAM 32 MB**, ROM 512 MB | [FAQ Redmi Watch 6][mi-faq] (bảng so sánh) |
| Bluetooth | BT 5.4 / BLE 5.4 | [Mi.com specs][mi-specs] |
| GNSS | Có GNSS độc lập (GPS, Galileo, GLONASS, BeiDou, QZSS) | [Mi.com specs][mi-specs] |
| Cảm biến liên quan | La bàn điện tử, gia tốc, con quay | [Mi.com specs][mi-specs] |
| Pin | 550 mAh (12 ngày dùng điển hình, 7 ngày khi bật AOD) | [Gizmochina][gizmo] |
| Điện thoại tương thích | Android 8.0+ / iOS 14+ qua Mi Fitness | [Mi.com specs][mi-specs] |

Ứng dụng có sẵn trên đồng hồ không có bản đồ hay dẫn đường. Tính năng gần nhất là "Running course" ([FAQ][mi-faq]).

### 1.2. Nền tảng ứng dụng: Xiaomi Vela JS

- Ứng dụng bên thứ ba trên đồng hồ Xiaomi chạy Vela là **Xiaomi Vela JS app**. Đây là mô hình "quick app" viết bằng JavaScript theo MVVM, dùng file `.ux`, và đóng gói thành **`.rpk`** ([Vela overview][vela-ov]).
- Công cụ: **AIoT-IDE** (dựa trên VS Code) kèm trình giả lập cho Windows 10+, macOS 12+ và Ubuntu ([Vela FAQ][vela-faq]).
- **Redmi Watch 6 là thiết bị đích của Vela JS.** Tài liệu API ghi rõ Redmi Watch 6 hỗ trợ `geolocation` ([geolocation][vela-geo]) và `vibrator.vibrate` ([vibrator][vela-vib]). Bảng thiết bị ở trang đa màn hình mới liệt kê Redmi Watch 5 (432×514, 216 dp, cùng độ phân giải với Watch 6), chưa có Watch 6 ([multi-screens][vela-ms]).

**API liên quan đến dẫn đường** (đều đã xác minh trong tài liệu):

| Nhu cầu | API Vela JS | Ghi chú |
|---|---|---|
| Nhận dữ liệu từ điện thoại | `@system.interconnect`: `instance()`, `send({data})`, `onmessage`, `onopen`, `onclose`, `getReadyState()`, `diagnosis()` | Dữ liệu nhận về là **String**. Không ghi giới hạn kích thước. Gói `.rpk` phải trùng package name và **ký cùng chứng chỉ** với app Android ([interconnect][vela-ic]). |
| Lưu dữ liệu bản đồ | `@system.file`: `writeArrayBuffer`, `readArrayBuffer`, `writeText`, `list`, `delete`, `mkdir`... dưới `internal://files/` hoặc `internal://cache/` | Không ghi quota. Tài liệu khuyên dọn file vì bộ nhớ hạn chế ([file][vela-file]). |
| Hiển thị ảnh | Component `image`, `src` hỗ trợ "local and cloud paths", định dạng **PNG/JPG** | Ví dụ trong tài liệu chỉ dùng đường dẫn tài nguyên (`/common/...`). **Chưa xác nhận** đọc được `internal://files/...` ([image][vela-img]). |
| Vẽ 2D | **Không có `canvas`** | Danh sách component chỉ gồm div, list, scroll, stack, swiper, text, image, image-animator, progress, marquee, chart, qrcode, barcode và các component form ([components][vela-comp]). |
| Rung | `vibrator.vibrate({mode: 'long' \| 'short'})` | Có trên Redmi Watch 6. `start/stop` (rung theo mẫu) **chỉ có trên Watch S5** ([vibrator][vela-vib]). |
| Giữ màn hình sáng | `brightness.setKeepScreenOn` | ([brightness][vela-br]) |
| GPS trên đồng hồ | `geolocation.getLocation`, `subscribe` | Hỗ trợ Redmi Watch 6 ([geolocation][vela-geo]) |
| Chạy nền | Chỉ khi khai báo `config.background.features` (`system.audio`, `system.request`, `system.geolocation`). Bị kiểm duyệt khi phát hành. | ([background][vela-bg]) |
| Bộ nhớ | Không có con số giới hạn. Yêu cầu "relatively low memory footprint". | ([memory][vela-mem]) |

### 1.3. Cài đặt ứng dụng lên đồng hồ: điểm nghẽn lớn nhất

| Đường cài | Trạng thái | Nguồn |
|---|---|---|
| Kho ứng dụng / tải từ đồng hồ | **Không có.** Xiaomi xác nhận Redmi Watch 5 "does not support downloading third-party Apps". Chưa có tuyên bố riêng cho Watch 6. | [Mi.com KA-674516][mi-rw5] |
| Mi Fitness → Debug → Third-Party Apps → "Install third app" | Có trong tài liệu chính thức, nhưng menu debug được "provided through business group". Muốn phát triển phải **liên hệ Xiaomi qua email**. | [Vela FAQ][vela-faq] |
| Debug trên thiết bị thật bằng AIoT-IDE | **Chỉ hỗ trợ Xiaomi Watch S4**, và chỉ mở cho "specific partners". | [Device debug][vela-dbg] |
| **Gadgetbridge** (mã nguồn mở) | Hỗ trợ "Flashing (watchface, firmware, **rpk**)" và quản lý app cho các thiết bị "Xiaomi protobuf". Tính năng cài rpk merge 03/2026, mới thử trên Mi Band 9. **Redmi Watch 6** được ghi là "Mostly supported", cần auth key lấy từ tài khoản Mi Fitness. | [GB Xiaomi protobuf][gb-proto], [PR #5864][gb-5864], [GB Xiaomi list][gb-xiaomi], [GB auth key][gb-auth] |

**Đánh giá:** Đường thực tế nhất cho dự án cá nhân là **Gadgetbridge**. Chưa ai xác nhận việc cài `.rpk` trên Redmi Watch 6 qua Gadgetbridge, nên đây là việc đầu tiên phải thử. Song song nên gửi email xin quyền nhà phát triển theo hướng dẫn trong [Vela FAQ][vela-faq].

### 1.4. Kết nối điện thoại ↔ đồng hồ: phân biệt các lớp

| Lớp | Có dùng được không? | Ghi chú |
|---|---|---|
| **BLE GATT tiêu chuẩn** (tự quét, kết nối, ghi characteristic) | **Không.** | Đồng hồ không mở GATT service tùy chỉnh cho bên thứ ba. Kết nối được quản lý bởi Mi Fitness hoặc Gadgetbridge. |
| **Giao thức độc quyền Xiaomi** (protobuf, có mã hóa và xác thực) | Chỉ gián tiếp | Gadgetbridge đã reverse-engineer giao thức này. Tin nhắn tới app `.rpk` là command type 20, đi qua **Bluetooth RFCOMM** ([PR #7204][gb-7204]). Dự án **không tự cài lại giao thức này**, chỉ dùng qua Gadgetbridge hoặc SDK. |
| **SDK chính thức Xiaomi** (Android ↔ Mi Fitness ↔ `interconnect`) | Có, nếu được Xiaomi cấp quyền | Cần gói "Xiaomi Wear Third-Party App Capability Open Interface" và chữ ký khớp ([interconnect][vela-ic]). |
| **Gadgetbridge Intent API** | Có, ở mức thử nghiệm | Intent `SEND_WATCH_APP_MESSAGE` (extras `device`, `appId`, `payload`), merge 02/11/2026, mới thử trên **Smart Band 10** ([PR #7204][gb-7204]). Chiều ngược lại (đồng hồ → điện thoại) nằm ở [PR #7250][gb-7250], **chưa merge**. Lưu ý: tin nhắn gửi tới app đang đóng sẽ bị mất. |
| **Notification forwarding qua Mi Fitness** | **Có, ổn định** | Mi Fitness chuyển notification từ điện thoại sang đồng hồ khi đã bật quyền truy cập thông báo ([FAQ][mi-faq]). Đồng hồ rung mặc định. Chỉ hiển thị văn bản, lưu tối đa 10 thông báo. |
| **Gadgetbridge navigation** | Có cho "Xiaomi protobuf" | Gửi chỉ dẫn dưới dạng **notification có icon hướng rẽ**, nhận từ OsmAnd, CoMaps hoặc notification của Google Maps ([GB navigation][gb-nav], [GB nav apps][gb-navapps]). Không có bản đồ. |

**Hệ quả quan trọng:** Gadgetbridge và Mi Fitness **không thể cùng kết nối** với đồng hồ. Dùng Gadgetbridge nghĩa là bỏ Mi Fitness, mất đồng bộ sức khỏe lên Xiaomi Cloud và một số tính năng khác. Nếu sau đó ghép lại đồng hồ với Mi Fitness, auth key cũ sẽ mất hiệu lực ([GB auth key][gb-auth]).

---

## 2. Tài liệu và nguồn tham khảo

**Xiaomi, chính thức**

- [Redmi Watch 6 – Specs (mi.com/global)][mi-specs]
- [Redmi Watch 6 – FAQ KA-694585][mi-faq], [FAQ NFC KA-694584][mi-faq-nfc]
- [Redmi Watch 6 – Overview][mi-ov]
- [Redmi Watch 5 – không hỗ trợ tải app bên thứ ba (KA-674516)][mi-rw5]
- Xiaomi Vela JS docs: [Overview][vela-ov] · [FAQ][vela-faq] · [Device debug][vela-dbg] · [Multi-screens][vela-ms] · [Components][vela-comp] · [interconnect][vela-ic] · [file][vela-file] · [image][vela-img] · [vibrator][vela-vib] · [geolocation][vela-geo] · [brightness][vela-br] · [background running][vela-bg] · [memory][vela-mem]

**Mã nguồn mở**

- Gadgetbridge: [Danh sách thiết bị Xiaomi][gb-xiaomi] · [Xiaomi protobuf (tính năng chung)][gb-proto] · [Lấy auth key][gb-auth] · [Navigation][gb-nav] · [Navigation apps][gb-navapps] · [PR #5864 cài rpk][gb-5864] · [PR #7204 gửi tin nhắn tới app rpk][gb-7204] · [PR #7250 hai chiều (đang mở)][gb-7250]

**Bản đồ và định tuyến**

- [Google Routes API – vùng hỗ trợ xe hai bánh (có Việt Nam)][g-2w]
- [Vietmap Maps API][vm-api] · [Vietmap Route v4 (tham số `vehicle`: car/motorcycle/truck)][vm-route] · [Vietmap Android SDK][vm-sdk]
- [Valhalla API reference (costing `motor_scooter`, `motorcycle`)][valhalla]
- [MapLibre Navigation Android][ml-nav]

**Khác**

- [GSMArena – Redmi Watch 6][gsm] · [Gizmochina – ra mắt Redmi Watch 6][gizmo]

---

## 3. Kiến trúc hệ thống đề xuất

### 3.1. Tổng thể

```
┌──────────────────────── ĐIỆN THOẠI ANDROID (Redmi Navigator) ────────────────────────┐
│ app (Compose UI, MVVM)                                                               │
│   ├─ map        : MapLibre Android, vẽ tuyến, marker                                 │
│   ├─ routing    : RoutingProvider (Vietmap | Google Routes | Valhalla tự host)       │
│   ├─ location   : FusedLocationProvider, lọc nhiễu, phát hiện mất GPS                │
│   ├─ navigation : NavigationEngine (thuần Kotlin, unit test): snap-to-route,         │
│   │               khoảng cách tới điểm rẽ, mốc 500/200/50/0 m, off-route, reroute    │
│   ├─ notification: thông báo tiếng Việt, chống trùng, foreground service             │
│   ├─ smartwatch : WatchBridge (interface)                                            │
│   │     ├─ NotificationBridge   (luôn có, qua Mi Fitness)                            │
│   │     ├─ GadgetbridgeBridge   (Intent API → app rpk)                               │
│   │     ├─ XiaomiSdkBridge      (nếu Xiaomi cấp SDK)                                 │
│   │     └─ WatchMapRenderer     (render tile/khung ảnh cho đồng hồ)                  │
│   └─ data       : Room (yêu thích, lịch sử), DataStore (cấu hình)                    │
└───────────────────────────────┬──────────────────────────────────────────────────────┘
                                │ Bluetooth (do Mi Fitness hoặc Gadgetbridge quản lý)
┌───────────────────────────────▼──────────── REDMI WATCH 6 ───────────────────────────┐
│ App Vela JS "Redmi Navigator" (.rpk)                                                 │
│   ├─ interconnect: nhận gói TILE / STATE / ROUTE / CMD                               │
│   ├─ file: cache tile tại internal://files/tiles/                                    │
│   ├─ UI: stack { tile images (định vị tuyệt đối) + mũi tên + header rẽ + footer }    │
│   └─ vibrator: rung short/long ở các mốc                                             │
└──────────────────────────────────────────────────────────────────────────────────────┘
```

Nguyên tắc: **NavigationEngine không biết gì về bản đồ hay đồng hồ.** Nó nhận `Location` và `Route` rồi phát `NavState` dạng Flow. Mọi đầu ra (UI điện thoại, notification, đồng hồ) đều là subscriber. Nhờ vậy có thể thay nhà cung cấp bản đồ hoặc đường kết nối đồng hồ mà không động vào logic dẫn đường.

### 3.2. Hiển thị bản đồ trên đồng hồ khi không có canvas

Vì Vela JS không có canvas, đồng hồ **không tự vẽ đường phố**. Có ba chiến lược, sắp theo thứ tự ưu tiên. Spike G0 sẽ quyết định chọn chiến lược nào.

**S1 – Tile hành lang tuyến, nạp trước (đề xuất chính)**

1. Khi bắt đầu dẫn đường, điện thoại render các tile **dọc hành lang tuyến**, chẳng hạn rộng ±300 m, zoom 16, tile 256 px. Tile dùng PNG bảng màu 16–32 màu, style tối giản (đường, tên đường chính) và **tuyến màu xanh vẽ sẵn**.
2. Điện thoại đẩy tile lên đồng hồ, đồng hồ lưu bằng `file.writeArrayBuffer`. Ước lượng sơ bộ: tuyến 10 km cần khoảng 60–120 tile, mỗi tile 4–12 KB, tức khoảng 0,5–1,5 MB. Con số thật phải đo.
3. Khi đang chạy, điện thoại chỉ gửi gói `STATE` khoảng 100 byte mỗi 1–2 giây, và chỉ gửi khi có thay đổi: vị trí đã snap, hướng đi, loại rẽ kế tiếp, khoảng cách, tên đường, quãng còn lại.
4. Đồng hồ dịch các `image` tile trong `stack` để vị trí người dùng luôn ở giữa-dưới màn hình. Mũi tên vị trí là một `image` xoay theo hướng.
5. Khi tính lại đường, chỉ nạp thêm tile của đoạn mới. Trong lúc chờ, hiển thị tuyến cũ kèm nhãn "Đang tính lại đường".

- Ưu điểm: rất ít tải Bluetooth khi đang chạy, phản hồi nhanh, chịu được mất kết nối ngắn.
- Rủi ro: cần `image` đọc được `internal://files`. Nạp ban đầu mất thời gian, chưa đo được. Xoay cả bản đồ theo hướng đi phụ thuộc vào việc `transform: rotate` trên `stack` có chạy mượt không. Nếu không, dùng **bản đồ hướng Bắc + mũi tên xoay**.

**S2 – Đẩy khung hình (dự phòng cho S1)**

Điện thoại render sẵn một ảnh khoảng 216×258 px (phóng lên toàn màn hình), xoay theo hướng đi, đã có tuyến và vị trí. Ảnh được gửi khi đã đi thêm hơn 20 m hoặc đổi hướng hơn 15°, tức khoảng 3–5 giây một lần ở tốc độ xe máy. Cách này đơn giản phía đồng hồ, xoay bản đồ dễ, nhưng tải Bluetooth cao và phụ thuộc mạnh vào độ trễ.

**S3 – "Vector-lite" bằng div (dùng khi `image` không đọc được file động)**

Tuyến và 10–30 đoạn đường quanh vị trí được vẽ bằng các `div` mảnh, định vị tuyệt đối và xoay bằng `transform`. Không có nền đường phố chi tiết, nhưng vẫn thấy tuyến xanh, ngã rẽ và mũi tên. Dữ liệu chỉ là tọa độ, nên rất nhẹ.

> Cả ba chiến lược đều là **bản đồ thật hiển thị trên đồng hồ**, không phải giả lập trên điện thoại. Nếu G0 cho thấy không cài được `.rpk` lên Watch 6, dự án sẽ ghi rõ là **chưa đạt được bản đồ trên đồng hồ**, và chỉ dùng phương án notification.

### 3.3. Giao thức tin nhắn (bản nháp)

Dùng JSON nhỏ gọn, vì `interconnect` nhận dữ liệu dạng String. Tile nhị phân được mã hóa base64 và chia khối.

```
{"t":"HELLO","v":1,"res":[432,514]}                     đồng hồ ↔ điện thoại, bắt tay
{"t":"ROUTE","id":17,"bbox":[...],"z":16,"tiles":[[x,y],...],"total":84}
{"t":"TILE","id":17,"x":52031,"y":30212,"i":0,"n":3,"b64":"..."}   chia khối ≤ N byte (đo ở G0)
{"t":"STATE","id":17,"seq":901,"lat":10.77612,"lon":106.70098,"hdg":87,
 "man":"R","dist":200,"st":"Lê Lợi","rem":3500,"eta":540,"off":0}
{"t":"ALERT","kind":"TURN_200","vib":"short"}
{"t":"END","reason":"ARRIVED"}
{"t":"ACK","id":17,"have":[[x,y],...]}                   đồng hồ → điện thoại (nếu có kênh hai chiều)
```

- `seq` tăng dần để đồng hồ bỏ qua gói cũ. Gói `STATE` chỉ gửi khi có thay đổi đáng kể, tối đa khoảng 1 Hz.
- Nếu chưa có kênh hai chiều (Gadgetbridge PR #7250 chưa merge), điện thoại gửi lại tile theo lịch, và đồng hồ bỏ qua tile đã có.

---

## 4. Công nghệ nên sử dụng

### 4.1. Ứng dụng Android

| Hạng mục | Lựa chọn |
|---|---|
| Ngôn ngữ, UI | Kotlin, Jetpack Compose, Material 3 |
| Kiến trúc | MVVM + Clean Architecture, chia Gradle module: `app`, `core:map`, `core:location`, `core:navigation`, `core:routing`, `core:smartwatch`, `core:notification`, `core:data` |
| Bất đồng bộ | Coroutines, Flow |
| DI | Hilt |
| Lưu trữ | Room (yêu thích, lịch sử), DataStore (cấu hình) |
| Mạng | Retrofit/OkHttp + kotlinx.serialization, retry có backoff |
| Vị trí | Fused Location Provider; Foreground Service kiểu `location` |
| Bản đồ | **MapLibre Android** (mã nguồn mở, không khóa nhà cung cấp, render offline được). Style và tile lấy từ Vietmap hoặc nguồn tự host. |
| Render ảnh cho đồng hồ | MapLibre `MapSnapshotter` hoặc renderer riêng bằng `android.graphics.Canvas` từ dữ liệu vector, rồi lượng tử hóa màu PNG |
| Kiểm thử | JUnit5, Turbine, mô phỏng GPS bằng tệp GPX phát lại |
| API key | `local.properties` / `secrets-gradle-plugin`, **không commit** |

### 4.2. So sánh định tuyến (trọng tâm: xe máy tại Việt Nam)

| Dịch vụ | Xe máy | Dữ liệu VN | Chi phí, điều khoản | Offline | Đánh giá |
|---|---|---|---|---|---|
| **Vietmap Route v4** | **Có** `vehicle=motorcycle` ([Route v4][vm-route]) | Dữ liệu Việt Nam chuyên sâu, có địa chỉ, POI và tìm kiếm tiếng Việt | Cần API key, có gói miễn phí giới hạn (cần kiểm tra bảng giá) | Không | **Mặc định đề xuất** cho cả tìm kiếm và định tuyến |
| **Google Routes API** | **Có** `TWO_WHEELER`, Việt Nam nằm trong vùng hỗ trợ ([coverage][g-2w]) | Rất tốt, POI phong phú | Trả phí theo lượt. Điều khoản Google hạn chế hiển thị kết quả trên bản đồ không phải Google, cần đọc kỹ trước khi dùng với MapLibre. | Không | Provider thay thế, dùng để so sánh chất lượng |
| **Valhalla** (tự host, OSM) | **Có** costing `motor_scooter` và `motorcycle` ([API][valhalla]) | Chất lượng OSM ở Việt Nam không đều, thiếu dữ liệu cấm xe máy và đường một chiều theo giờ | Miễn phí, tự vận hành server | **Có** (tile Valhalla chạy được trên máy chủ cá nhân) | Phương án độc lập, không phụ thuộc nhà cung cấp |
| **GraphHopper** | Profile scooter/motorcycle tùy chỉnh | OSM | Bản tự host miễn phí, API có trả phí | Có | Tương đương Valhalla, ưu tiên thấp hơn |
| **OSRM** | Không có profile xe máy sẵn, phải viết Lua | OSM | Miễn phí, tự host | Có | **Không khuyến nghị** |

Không dùng server demo công cộng (`router.project-osrm.org`, máy chủ demo Valhalla/GraphHopper, tile OSM công cộng) cho bản dùng thật, vì vi phạm chính sách sử dụng.

### 4.3. Ứng dụng đồng hồ

- Xiaomi Vela JS, phát triển bằng AIoT-IDE và trình giả lập 432×514.
- Ngôn ngữ: JavaScript (`.ux`).
- Ngân sách bộ nhớ: tối đa khoảng 9–12 tile cùng lúc trong cây DOM (lưới 3×3 hoặc 3×4), giải phóng tile ra khỏi vùng nhìn, giữ tổng dung lượng cache dưới vài MB.

### 4.4. Môi trường máy hiện tại

Thư mục dự án đang trống. Máy có **JDK 7/8**, quá cũ cho Android Gradle Plugin hiện đại. Cần cài **Android Studio** (đã kèm JBR 21), Android SDK 35+, và Node.js cùng AIoT-IDE cho phần đồng hồ.

---

## 5. Phương án kết nối điện thoại ↔ đồng hồ (theo thứ tự ưu tiên)

| Hạng | Phương án | Hiển thị bản đồ? | Yêu cầu | Rủi ro |
|---|---|---|---|---|
| A | **SDK chính thức Xiaomi qua Mi Fitness + app `.rpk`** | Có | Xiaomi cấp quyền và SDK (gửi email theo Vela FAQ), ký chung chứng chỉ | Có thể không được phản hồi |
| B | **Gadgetbridge + app `.rpk`** (cài rpk bằng Gadgetbridge, gửi dữ liệu qua Intent `SEND_WATCH_APP_MESSAGE`) | Có | Auth key, bỏ Mi Fitness, cài bản Gadgetbridge mới (sau 02/11/2026) | Chưa thử trên Watch 6. Mất tin nhắn khi app đóng. Kênh hai chiều chưa merge. |
| C | Gadgetbridge navigation (notification có icon hướng rẽ) | Không, chỉ icon và chữ | Như B, không cần rpk | Ổn định hơn B |
| D | **Notification Android → Mi Fitness → đồng hồ** | Không, chỉ chữ | Bật quyền thông báo cho Redmi Navigator trong Mi Fitness | Mi Fitness có thể gộp hoặc trễ thông báo. Chỉ gửi tại các mốc để tránh spam. |

Không can thiệp firmware. Không tự viết lại giao thức Bluetooth của Xiaomi.

---

## 6. Các giới hạn cần chấp nhận

1. **Không có canvas.** Đồng hồ chỉ hiển thị ảnh do điện thoại render sẵn và các phần tử UI đơn giản. Không có bản đồ vector mượt như Google Maps; thực tế sẽ giống bản đồ trên đồng hồ GPS phổ thông.
2. **RAM 32 MB.** Phải giới hạn số tile trong bộ nhớ và kích thước từng ảnh.
3. **Băng thông và độ trễ chưa biết.** Dữ liệu đi qua Mi Fitness hoặc Gadgetbridge trên RFCOMM, phải mã hóa base64 (tăng khoảng 33%). Tần suất cập nhật thực tế có thể chỉ 1 lần/giây cho gói trạng thái và chậm hơn nhiều cho ảnh.
4. **Ứng dụng đồng hồ phải ở tiền cảnh.** Chạy nền chỉ dành cho audio, request và geolocation. Khi màn hình tắt hoặc chuyển sang mặt đồng hồ, UI không cập nhật, và tin nhắn gửi tới app đang đóng có thể mất. Dùng `setKeepScreenOn` khi dẫn đường; pin đồng hồ sẽ hao nhanh hơn đáng kể.
5. **Rung chỉ có hai kiểu, `short` và `long`.** Không tạo được mẫu rung riêng trên Watch 6.
6. **Cài đặt khó.** Không có kho ứng dụng. Mỗi lần cập nhật app đồng hồ phải cài `.rpk` thủ công.
7. **Gadgetbridge loại trừ Mi Fitness.** Không thể dùng song song hai ứng dụng.
8. **Firmware thay đổi.** Bản cập nhật HyperOS có thể làm hỏng đường Gadgetbridge.
9. **Dữ liệu xe máy.** Chất lượng tuyến xe máy phụ thuộc nhà cung cấp. Không dùng tuyến ô tô thay thế.
10. **Định vị.** GPS trên điện thoại kém trong hẻm và giữa nhà cao tầng, cần lọc nhiễu và ngưỡng off-route thích hợp. GNSS trên đồng hồ là phương án tương lai, nhưng hao pin.

---

## 7. Kế hoạch phát triển theo giai đoạn

### G0 – Spike khả thi đồng hồ (1–2 tuần, **làm đầu tiên**, cần đồng hồ thật)

| Bước | Việc cần làm | Tiêu chí "đạt" |
|---|---|---|
| G0.1 | Cài AIoT-IDE, tạo app Vela JS "hello" 432×514, chạy trên trình giả lập | Chạy được trên trình giả lập |
| G0.2 | Trên trình giả lập: `writeArrayBuffer` ghi PNG vào `internal://files/`, rồi `image src` đọc lại; thử 9 tile trong `stack`, dịch và xoay bằng `transform` | Ảnh hiển thị; dịch tile mượt (≥ 10 fps cảm nhận) |
| G0.3 | Gửi email xin quyền nhà phát triển Vela (theo [Vela FAQ][vela-faq]) | Có phản hồi (không chặn tiến độ) |
| G0.4 | Thử cài `.rpk` lên Redmi Watch 6 bằng Gadgetbridge (cần sao lưu dữ liệu Mi Fitness, lấy auth key trước) | App hiện trên đồng hồ và mở được |
| G0.5 | App Android thử nghiệm gửi tin qua Intent `SEND_WATCH_APP_MESSAGE` và đo: kích thước tối đa mỗi gói, số gói/giây, độ trễ, tỷ lệ mất | Có số liệu cụ thể |
| G0.6 | Lặp lại G0.2 trên đồng hồ thật | Quyết định S1, S2 hay S3 |

**Cổng quyết định:** Nếu G0.4 hoặc G0.5 thất bại và Xiaomi không cấp SDK, dừng mục tiêu bản đồ trên đồng hồ, chuyển sang phương án C/D và báo cáo rõ.

### G2 – Ứng dụng Android cơ bản (song song với G0)

Tạo project nhiều module, UI Compose, MapLibre, tìm kiếm (Vietmap), chọn phương tiện, hiển thị tuyến và tuyến thay thế, Room cho yêu thích và lịch sử. Tiêu chí hoàn thành: **build APK thành công** và tìm đường xe máy trên máy thật.

### G3 – Navigation Engine

Snap-to-route, khoảng cách tới điểm rẽ, cảnh báo 500/200/50/0 m kèm chống trùng, phát hiện đi sai tuyến (ví dụ lệch hơn 40 m trong ≥ 3 mẫu liên tiếp, có trễ theo độ chính xác GPS), tự động tính lại đường có giới hạn tần suất, phát hiện đã đến nơi, xử lý mất GPS. Foreground Service, notification tiếng Việt, khôi phục trạng thái sau khi tiến trình bị thu hồi. **Unit test kèm phát lại GPX**.

### G4 – Tích hợp đồng hồ

Lớp `WatchBridge` với các triển khai đã chọn từ G0. App Vela JS hoàn chỉnh: header hướng rẽ, khoảng cách, tên đường, bản đồ, mũi tên, quãng còn lại, rung. Bộ render tile và hàng đợi gửi có ưu tiên (`STATE` luôn đi trước `TILE`). Đo độ trễ từ GPS trên điện thoại đến màn hình đồng hồ.

### G5 – Kiểm thử thực tế

Chạy theo checklist trong yêu cầu: khóa màn hình, sai đường, mất Bluetooth, đo pin điện thoại và đồng hồ trên 30 và 60 phút. Mọi kết quả ghi vào `docs/05-ket-qua-kiem-thu.md`, đánh dấu rõ hạng mục nào đã thử trên Watch 6 thật.

### Trạng thái nghiệm thu hiện tại

| Chức năng | Trạng thái |
|---|---|
| Tất cả hạng mục ở mục 13 của yêu cầu | **Chưa bắt đầu.** Giai đoạn 1 chỉ gồm nghiên cứu, chưa viết code. |
| Bản đồ trên đồng hồ | **Khả thi có điều kiện**, chờ Spike G0 trên thiết bị thật |

---

## 8. Phương án tối ưu đề xuất

**"Điện thoại tính và render, đồng hồ hiển thị."**

1. **Điện thoại:** Kotlin, Compose, MapLibre. **Vietmap** cho tìm kiếm và định tuyến xe máy, với `RoutingProvider` có thể đổi sang Google Routes `TWO_WHEELER` hoặc Valhalla `motor_scooter` tự host. NavigationEngine thuần Kotlin chạy trong Foreground Service.
2. **Đồng hồ:** app **Xiaomi Vela JS (`.rpk`)** hiển thị **tile hành lang tuyến nạp trước** (S1), có tuyến xanh vẽ sẵn, vị trí và mũi tên cập nhật từ gói `STATE` nhỏ, rung `short`/`long` tại các mốc.
3. **Kết nối:** ưu tiên SDK chính thức của Xiaomi nếu được cấp. Nếu không, dùng **Gadgetbridge** (cài rpk và gửi dữ liệu qua Intent API).
4. **Luôn có dự phòng:** notification tiếng Việt qua Mi Fitness (hoặc navigation notification của Gadgetbridge), chỉ gửi tại các mốc.
5. **Rủi ro cốt lõi** (cài rpk lên Watch 6, `image` đọc file động, băng thông) được kiểm chứng ngay trong **Spike G0**, trước khi đầu tư vào giao diện đồng hồ.

[mi-specs]: https://www.mi.com/global/product/redmi-watch-6/specs/
[mi-faq]: https://www.mi.com/global/support/faq/details/KA-694585/
[mi-faq-nfc]: https://www.mi.com/global/support/faq/details/KA-694584/
[mi-ov]: https://www.mi.com/ae-en/product/redmi-watch-6/
[mi-rw5]: https://www.mi.com/uk/support/article/KA-674516/
[gsm]: https://m.gsmarena.com/xiaomi_redmi_watch_6-14281.php
[gizmo]: https://www.gizmochina.com/2025/10/23/redmi-watch-6-launched-specs-price/
[vela-ov]: https://iot.mi.com/vela/quickapp/en/guide/
[vela-faq]: https://iot.mi.com/vela/quickapp/en/guide/other/faq.html
[vela-dbg]: https://iot.mi.com/vela/quickapp/en/tools/devicedebug/start.html
[vela-ms]: https://iot.mi.com/vela/quickapp/en/guide/multi-screens/
[vela-comp]: https://iot.mi.com/vela/quickapp/en/components/
[vela-ic]: https://iot.mi.com/vela/quickapp/en/features/network/interconnect.html
[vela-file]: https://iot.mi.com/vela/quickapp/en/features/data/file.html
[vela-img]: https://iot.mi.com/vela/quickapp/en/components/basic/image.html
[vela-vib]: https://iot.mi.com/vela/quickapp/en/features/system/vibrator.html
[vela-geo]: https://iot.mi.com/vela/quickapp/en/features/system/geolocation.html
[vela-br]: https://iot.mi.com/vela/quickapp/en/features/system/brightness.html
[vela-bg]: https://iot.mi.com/vela/quickapp/en/guide/framework/other/background-running.html
[vela-mem]: https://iot.mi.com/vela/quickapp/en/guide/best-practice/memory.html
[gb-xiaomi]: https://gadgetbridge.org/gadgets/wearables/xiaomi/
[gb-proto]: https://gadgetbridge.org/basics/topics/xiaomi-protobuf/
[gb-auth]: https://gadgetbridge.org/basics/pairing/huami-xiaomi-server/
[gb-nav]: https://gadgetbridge.org/basics/features/navigation/
[gb-navapps]: https://gadgetbridge.org/basics/integrations/navigation/
[gb-5864]: https://codeberg.org/Freeyourgadget/Gadgetbridge/pulls/5864
[gb-7204]: https://codeberg.org/Freeyourgadget/Gadgetbridge/pulls/7204
[gb-7250]: https://codeberg.org/Freeyourgadget/Gadgetbridge/pulls/7250
[g-2w]: https://developers.google.com/maps/documentation/routes/coverage-two-wheeled
[vm-api]: https://maps.vietmap.vn/docs/map-api/overview/
[vm-route]: https://maps.vietmap.vn/docs/map-api/route-version/route-v4/
[vm-sdk]: https://maps.vietmap.vn/docs/sdk-mobile/sdk-android/
[valhalla]: https://valhalla.github.io/valhalla/api/turn-by-turn/api-reference
[ml-nav]: https://github.com/maplibre/maplibre-navigation-android

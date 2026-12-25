# Spike G0 – Kiểm chứng khả năng hiển thị bản đồ trên Redmi Watch 6

Cập nhật: 22/12/2026 · Trạng thái: **đã có prototype, chưa thử trên đồng hồ thật**

## 1. Prototype đã có

Thư mục `watch-app/` chứa ứng dụng Xiaomi Vela JS, build bằng `aiot-toolkit` 2.0.5 (công cụ npm chính thức của Xiaomi):

```powershell
cd D:\Hoc\RedmiNavigator\watch-app
npm install                          # đã cài sẵn
node tools\make-test-assets.js       # tạo lại ảnh test (nếu cần)
npx aiot build                       # → dist\com.redminavigator.debug.0.1.0.rpk (~33 KB)
```

| Trang | Kiểm tra gì | Ý nghĩa với dự án |
|---|---|---|
| 1. Ảnh đóng gói | `image` hiển thị PNG RGBA và PNG bảng màu 8-bit | Có dùng được PNG bảng màu (nhỏ hơn khoảng 40%) không |
| 2. Ghi + đọc ảnh từ file | base64 → `Uint8Array` → `file.writeArrayBuffer` → `<image src="internal://files/...">` | **Câu hỏi quyết định:** tile nhận từ điện thoại có hiển thị được không |
| 3. Lưới tile + di chuyển | 3×3 tile trong `stack`, dịch bằng `left/top` mỗi 100 ms; thử `transform: rotate` cho mũi tên | Độ mượt; có xoay được không, nếu không thì phải dùng bản đồ hướng Bắc |
| 4. Nhận dữ liệu điện thoại | `@system.interconnect`: đếm tin, byte, tin/s, B/s, tin mất (theo `seq`), độ trễ (theo `ts`), gửi ACK lại | Băng thông và độ trễ thực tế |

- Build thành công, không cảnh báo. File `.rpk` được ký bằng **khóa debug mặc định của toolkit**.
- Package `com.redminavigator` được đặt trùng app Android, vì tài liệu `interconnect` yêu cầu như vậy nếu đi qua SDK chính thức của Xiaomi.
- Tile test là ảnh tổng hợp đơn giản (khoảng 0,7 KB ở dạng bảng màu). Tile bản đồ thật sẽ lớn hơn, ước tính 5–15 KB, và cần đo lại.

## 2. Trình tự thử nghiệm (từ an toàn nhất)

### Bước A – Không đụng tới kết nối đồng hồ (làm được ngay)

| # | Việc | Tác động | Cần |
|---|---|---|---|
| A1 | Cài APK Redmi Navigator lên điện thoại. Trong Mi Fitness bật thông báo cho "Redmi Navigator". Dẫn đường ở chế độ **Mô phỏng** và quan sát đồng hồ. | Không. Chỉ thêm một app vào danh sách thông báo của Mi Fitness. | Điện thoại và đồng hồ |
| A2 | Xem trong Mi Fitness có mục **Me → About → Debug → Third-Party Apps** không (tài liệu Vela FAQ nhắc tới). Nếu có, cài `.rpk` qua đó. | Không đổi kết nối. Cài một app thử nghiệm lên đồng hồ, gỡ được. | Mi Fitness |
| A3 | Gửi email xin quyền nhà phát triển Vela (theo hướng dẫn trong Vela FAQ). Xin cả SDK phía Android để gửi dữ liệu qua Mi Fitness. | Không | – |
| A4 | Chạy trang 1–3 trên **trình giả lập Vela** (`aiot initEmulatorEnv`, `aiot createVVD`). | Tải khoảng 0,6–1 GB vào `C:\Users\<user>\.vela` (image hệ thống 366 MB). **Chờ bạn đồng ý.** | Ổ C còn trống |

Bước A1 kiểm chứng **phương án dự phòng D** (notification) trên thiết bị thật. Nếu A2 thành công thì không cần Gadgetbridge.

### Bước B – Gadgetbridge (thay đổi kết nối đồng hồ) – CHƯA THỰC HIỆN, CHỜ XÁC NHẬN

Chỉ làm khi A2 không có menu Debug và Xiaomi không phản hồi A3.

**Tác động:**
- Gadgetbridge và Mi Fitness **không thể cùng kết nối** với đồng hồ. Trong thời gian thử, đồng hồ không đồng bộ sức khỏe với Mi Fitness hay Xiaomi Cloud, và không nhận cập nhật firmware.
- Cần **auth key** của đồng hồ. Key nằm trên máy chủ Xiaomi và chỉ còn hiệu lực khi đồng hồ **vẫn được ghép đôi** với tài khoản Mi Fitness. Nếu hủy ghép đôi trong Mi Fitness, key mất hiệu lực ([Gadgetbridge – auth key](https://gadgetbridge.org/basics/pairing/huami-xiaomi-server/)).
- Các cách lấy key do Gadgetbridge liệt kê đều có rủi ro riêng. Cách "Xiaomi Cloud Tokens Extractor" yêu cầu **nhập mật khẩu tài khoản Xiaomi vào một script bên thứ ba**, nên **không khuyến nghị**.
- Hỗ trợ Redmi Watch 6 trong Gadgetbridge được ghi là "Mostly supported". Việc cài rpk và gửi tin tới app rpk **chưa ai xác nhận trên Watch 6**.

**Phương án an toàn và khôi phục (đề xuất, chưa kiểm chứng trên Watch 6):**
1. Đồng bộ toàn bộ dữ liệu trong Mi Fitness trước khi thử. **Không hủy ghép đôi** đồng hồ trong Mi Fitness.
2. Lấy auth key bằng cách không cần mật khẩu (ví dụ log của Mi Fitness, theo tài liệu Gadgetbridge).
3. Tắt Mi Fitness (Force stop), tắt quyền Bluetooth hoặc Thiết bị lân cận của Mi Fitness, rồi ghép đôi đồng hồ trong Gadgetbridge bằng key đó.
4. Thử cài `.rpk` và gửi tin qua Intent `SEND_WATCH_APP_MESSAGE` (trang 4 đo băng thông).
5. **Khôi phục:** xóa thiết bị trong Gadgetbridge (chọn không reset đồng hồ nếu có tùy chọn), bật lại quyền cho Mi Fitness rồi mở Mi Fitness. Đồng hồ vẫn thuộc tài khoản nên sẽ kết nối lại.
6. Phương án cuối cùng nếu bước 5 không kết nối lại được: reset đồng hồ và ghép đôi lại với Mi Fitness. Dữ liệu chưa đồng bộ trên đồng hồ sẽ mất, nên bước 1 là bắt buộc.

> Tôi sẽ không thực hiện hay yêu cầu bạn làm bước B cho tới khi bạn xác nhận đã đọc phần tác động ở trên.

## 3. Bảng kết quả (cập nhật sau mỗi lần thử)

| Mã | Kiểm tra | Môi trường | Kết quả | Ghi chú |
|---|---|---|---|---|
| G0.1 | Build `.rpk` bằng CLI | Windows, Node 26, aiot-toolkit 2.0.5 | ✅ Build OK | 33 KB, ký bằng key debug của toolkit |
| G0.2a | PNG RGBA/bảng màu đóng gói | – | ⏳ Chưa chạy | Cần emulator hoặc đồng hồ |
| G0.2b | Ảnh ghi ra `internal://files` hiển thị được | – | ⏳ Chưa chạy | **Quyết định chọn S1/S2 hay S3** |
| G0.2c | Dịch tile mượt, `transform: rotate` | – | ⏳ Chưa chạy | |
| G0.3 | Notification qua Mi Fitness lên đồng hồ | – | ⏳ Chưa chạy | Bước A1 |
| G0.4 | Cài `.rpk` lên Redmi Watch 6 | – | ⏳ Chưa chạy | Bước A2, sau đó tới B (nếu được xác nhận) |
| G0.5 | Băng thông và độ trễ | – | ⏳ Chưa chạy | Cần kênh truyền (SDK Xiaomi hoặc Gadgetbridge) |

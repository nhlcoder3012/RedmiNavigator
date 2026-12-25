# Giao thức điện thoại → đồng hồ (phiên bản 1, bản nháp)

Mã nguồn: `core/smartwatch/.../WatchProtocol.kt`. API `interconnect` của Vela nhận dữ liệu dạng **String**, nên giao thức dùng JSON với khóa ngắn để tiết kiệm byte.

| Loại | Khi nào gửi | Ví dụ | Kích thước |
|---|---|---|---|
| `ROUTE` | Khi bắt đầu dẫn đường và sau mỗi lần tính lại đường | `{"t":"ROUTE","v":1,"id":"…","pl":"<polyline5>","d":2500,"s":300}` | Tuyến được đơn giản hóa bằng Douglas–Peucker (sai số 6 m). Tuyến thẳng 2,5 km chỉ còn dưới 200 B. |
| `STATE` | Chỉ khi có thay đổi đáng kể (xem dưới), tối đa 1 lần/s, và ít nhất 10 s/lần để giữ kết nối | `{"t":"STATE","v":1,"q":7,"id":"…","la":10.7769,"lo":106.71,"h":90,"m":"R","md":200,"st":"Hàm Nghi","r":700,"e":84,"s":"N"}` | Dưới 200 B |
| `ALERT` | Tại các mốc 500/200/50/0 m | `{"t":"ALERT","v":1,"x":"Rẽ phải sau 200 m","vb":"short"}` | |
| `END` | Khi đến nơi hoặc kết thúc | `{"t":"END","v":1,"r":"ARRIVED"}` | |
| `TILE` | (Giai đoạn 4, chưa cài đặt) ảnh tile PNG base64 chia khối | – | Chờ kết quả Spike G0 |

Mã hướng rẽ `m`: `S` đi thẳng, `L`/`R` trái/phải, `SL`/`SR` chếch, `HL`/`HR` gắt, `KL`/`KR` giữ làn, `U` quay đầu, `RB`/`RX` vào/ra vòng xuyến, `A` đến nơi.
Trạng thái `s`: `N` đang dẫn đường, `OFF` sai tuyến, `RR` đang tính lại, `GPS` mất GPS, `ARR` đã đến.

**Điều kiện gửi STATE** (`WatchStateThrottler`): đổi điểm rẽ kế tiếp; đổi "bậc" khoảng cách (10 m khi dưới 100 m, 50 m khi dưới 1 km, 100 m khi từ 1 km trở lên); đổi trạng thái hoặc tuyến; di chuyển ≥ 8 m; đổi hướng ≥ 12°; hoặc đã 10 s chưa gửi.

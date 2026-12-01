# Bài làm CinemaBox – Database + Backend

Họ tên: Nguyễn Đăng Dương

Mã sinh viên: PTIT-HN-092

Lớp: CNTT2

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/rooms/{id}
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có): mốc 1 (commit `pha 1`) gồm I1, I2, I3 và GET /api/rooms/{id} — đã push trước phút 90.
Phần Fresher (F1, F2, F3, API khách hàng) và toàn bộ Mục 4.3 làm ở Pha 2.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Tôi không đọc `available_seats` lên Java rồi tính rồi ghi lại (kiểu đọc–sửa–ghi đó sẽ oversell khi hai request
đọc cùng một giá trị), mà giữ ghế bằng một câu UPDATE có điều kiện ngay trong cơ sở dữ liệu:
`UPDATE showtimes SET available_seats = available_seats - :q WHERE id = :id AND available_seats >= :q`
(`ShowtimeRepository.reserveSeats`). Cơ sở dữ liệu khoá dòng `showtimes` trong lúc UPDATE nên các request đồng thời
xếp hàng, và điều kiện `available_seats >= :q` được kiểm tra trên giá trị mới nhất; câu lệnh trả về 0 dòng nghĩa là
hết ghế và service ném `NotEnoughSeatsException` → 409 NOT_ENOUGH_SEATS. Nhờ vậy tổng vé bán ra không bao giờ vượt
số ghế ban đầu, `available_seats` không bao giờ âm, và request hợp lệ vẫn đặt được khi còn đủ ghế (không từ chối nhầm).
Ngoài ra `schema.sql` có `CHECK (available_seats >= 0)` để cơ sở dữ liệu tự chặn ở tầng cuối (Mục 4.3.4b).
Đã kiểm chứng bằng test đồng thời: 20 luồng cùng đặt một suất 5 ghế → đúng 5 vé CONFIRMED, 15 request nhận 409,
`available_seats = 0`; test hai suất chiếu bị đặt song song và test đồng thời lẫn request thanh toán lỗi
(`BookingConcurrencyTest`).

### Cách bạn hoàn tác khi thanh toán lỗi

Giữ ghế, gọi cổng thanh toán và ghi vé nằm trong **một** `@Transactional`: giữ ghế (UPDATE có điều kiện) → tính tiền
→ `PaymentGateway.charge(...)` → ghi vé CONFIRMED kèm `paymentRef`. `FakePaymentGateway` ném `PaymentFailedException`
(RuntimeException) nên transaction rollback: phần trừ ghế bị huỷ và không có dòng `bookings` nào được ghi, dữ liệu về
đúng như trước khi gọi — không cần code bù trừ thủ công và không có khoảng thời gian dữ liệu nửa vời. Kết quả là
402 PAYMENT_FAILED, số ghế giữ nguyên và không còn vé CONFIRMED nào của lần đặt đó.
Đã kiểm chứng bằng `BookingApiTest.thanhToanBiTuChoi_tra402_vaHoanTac`: sau khi nhận 402, test đọc lại cơ sở dữ liệu và
khẳng định `available_seats` đúng bằng giá trị ban đầu và bảng `bookings` không có dòng nào cho suất chiếu đó.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

`src/test/java/vn/rikkei/cinemabox/BookingApiTest` (gọi API qua MockMvc, kiểm tra cả dữ liệu trong H2):

| Test | Kiểm tra |
|---|---|
| `datVeHopLe_tra201_truGhe_vaCoPaymentRef` | 201, body đúng, trừ đúng số ghế, vé CONFIRMED có `paymentRef`, `createdAt` |
| `khachGold_duocGiam20PhanTram` | GOLD: 100.000 × 5 → 400.000 (giảm 20%, làm tròn xuống) |
| `quantityNgoaiKhoang_tra400` | quantity 7 → 400 VALIDATION_FAILED, `details[0].field = quantity`, dữ liệu không đổi |
| `khachHoacSuatChieuKhongTonTai_tra404` | customerId/showtimeId không có → 404 NOT_FOUND |
| `khongDuGhe_tra409_vaKhongDoiDuLieu` | đặt đúng bằng số ghế còn lại thì được; vượt → 409 NOT_ENOUGH_SEATS, ghế và vé không đổi |
| `thanhToanBiTuChoi_tra402_vaHoanTac` | **hoàn tác khi thanh toán lỗi**: 402, ghế nguyên vẹn, không có dòng bookings nào |
| `huyVe_traGhe_vaChanHuyHaiLan` | huỷ vé: 200 → CANCELLED + trả ghế; huỷ lần hai 409 INVALID_STATE (không trả ghế hai lần); vé không có 404 |
| `bodySai_tra400_khongBaoGio500` | thiếu trường → 400 VALIDATION_FAILED; JSON hỏng → 400 BAD_REQUEST (không 500) |

`src/test/java/vn/rikkei/cinemabox/BookingConcurrencyTest` (mỗi luồng một transaction thật):

| Test | Kiểm tra |
|---|---|
| `nhieuLuongCungMotSuat_khongBanVuot` | 20 luồng đặt cùng một suất 5 ghế: bán đúng 5, 15 request 409, ghế còn lại 0, mọi vé CONFIRMED có `paymentRef` |
| `nhieuLuongHaiSuat_moiSuatDungSoGhe` | 20 luồng chia hai suất (4 và 6 ghế): mỗi suất đúng số ghế, số ghế khớp số vé |
| `dongThoiLanThanhToanLoi_duLieuVanDung` | 10 luồng lẫn request 1 vé (thành công) và 6 vé (bị từ chối): mã trả về đúng, `ghế ban đầu = ghế còn lại + tổng vé CONFIRMED` |

`TestData` tạo phim/phòng/suất chiếu riêng cho từng test nên test không phụ thuộc id hay số dòng của `data.sql`.

`src/test/java/vn/rikkei/cinemabox/CustomerApiTest` (8 test cho Mục 4.2.4): tạo khách hợp lệ → 201, mặc định STANDARD,
đọc lại được; email trùng → 409 và không tạo bản ghi thứ hai; dữ liệu sai → 400 VALIDATION_FAILED, `details` nêu đúng
4 trường; `memberLevel` rỗng hoặc toàn khoảng trắng → 400 (không được mặc định STANDARD); body `text/plain` hoặc JSON
hỏng → 400 (không 500); xem chi tiết id không tồn tại → 404; danh sách mặc định page=0/size=8, email tăng dần, trang
vượt trả content rỗng, `page=-1`/`size=0`/`size=31`/`page=abc` → 400; trang cuối đúng số phần tử.
Chạy `./gradlew test`: 22 test, 0 lỗi.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Chống bán vượt số ghế khi nhiều người đặt cùng lúc | Ba hướng: khoá bi quan (`SELECT ... FOR UPDATE`), `@Version` (optimistic), hoặc UPDATE có điều kiện | Giữ UPDATE có điều kiện: một câu lệnh, cơ sở dữ liệu tự kiểm tra `available_seats >= q`, không phải xử lý `OptimisticLockException` ở tầng service. Kiểm chứng: test 20 luồng / 5 ghế bán đúng 5 vé, không âm ghế |
| 2 | Hoàn tác khi cổng thanh toán từ chối | AI đề xuất trừ ghế rồi nếu lỗi thì cộng lại ghế bằng code bù trừ | Bỏ cách bù trừ thủ công, sửa thành để cả ba bước nằm trong một transaction và cho exception rollback — ít đường sai hơn (không sợ quên cộng lại khi lỗi giữa chừng). Kiểm chứng: test 402 đọc lại DB thấy ghế nguyên vẹn, không có dòng bookings |
| 3 | F2: đếm vé theo thể loại, thể loại chưa bán được vé vẫn phải hiện | AI viết LEFT JOIN nhưng đặt `b.status = 'CONFIRMED'` ở WHERE | Sửa: chuyển điều kiện vào `ON` của bảng phải, vì để ở WHERE thì mọi thể loại không có vé bị loại khỏi kết quả (thành INNER JOIN). Kiểm chứng: chạy tệp SQL và đối chiếu với một câu SELECT viết theo cách khác (5 thể loại, số liệu khớp) |
| 4 | Validate `fullName` "từ 2 đến 80 ký tự sau khi bỏ khoảng trắng đầu cuối" | AI trim trong `@PrePersist` của entity | Sửa: trim ngay trong compact constructor của `CreateCustomerRequest`, vì `@PrePersist` chạy sau Bean Validation nên `" A "` vẫn lọt qua `@Size(min = 2)`. Kiểm chứng: POST `{"fullName":" A "}` → 400 với `details[0].field = fullName` |
| 5 | `memberLevel` không gửi thì mặc định STANDARD, gửi giá trị lạ thì 400 | AI gộp cả chuỗi rỗng `""`/khoảng trắng về `null` để "tiện mặc định", nên giá trị sai vẫn tạo được khách | Sửa: chỉ `null` (không gửi trường) mới mặc định STANDARD, `""` và `"   "` để `@Pattern` bắt → 400 VALIDATION_FAILED. Kiểm chứng: POST `{"memberLevel":""}` và `{"memberLevel":"   "}` đều 400, còn bỏ hẳn trường thì 201 STANDARD |
| 6 | Body `text/plain` và `{"quantity":1.5}` bị nhận nhầm | AI cho rằng đã đủ vì "đã có handler chung cho Exception"; thực tế Spring ném `HttpMediaTypeNotSupportedException` và Jackson tự cắt 1.5 → 1 | Sửa: thêm handler cho `HttpMediaTypeNotSupportedException` → 400 BAD_REQUEST, và tắt `ACCEPT_FLOAT_AS_INT` trong `JacksonConfig` để số thập phân bị từ chối khi đọc body. Kiểm chứng: text/plain "not json" → 400 (trước là 500), `quantity: 1.5` → 400 và không tạo vé, `quantity: 1` vẫn 201 |

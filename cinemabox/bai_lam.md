# Bài làm CinemaBox – Database + Backend

Họ tên: Phạm Viết Quân
Mã sinh viên: B24DTCN378
Lớp: CNTT1

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/showtimes/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Em sử dụng cơ chế Khóa bi quan (Pessimistic Locking) thông qua truy vấn `@Lock(LockModeType.PESSIMISTIC_WRITE)` (`SELECT ... FOR UPDATE`) trên bản ghi suất chiếu của bảng `showtimes` ngay khi bắt đầu giao dịch đặt vé. Phương pháp này đảm bảo tại một thời điểm, chỉ một giao dịch được quyền đọc và trừ số ghế của suất chiếu đó, loại bỏ hoàn toàn race condition (lost update / dirty read). Đồng thời, ở tầng CSDL em bổ sung ràng buộc `CHECK (available_seats >= 0)` trong `schema.sql` như một chốt chặn an toàn tuyệt đối. Em đã kiểm chứng bằng kiểm thử đa luồng `concurrentBooking_NeverOversells()` trong `Pha2Test` với 10 luồng đặt vé đồng thời vào suất chiếu 10 ghế: kết quả bán chính xác 10 ghế cho 5 request đầu, 5 request sau bị từ chối 409 NOT_ENOUGH_SEATS, số ghế còn lại đúng bằng 0 và không bao giờ âm.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ nghiệp vụ đặt vé trong `BookingService.create` được khai báo `@Transactional(rollbackFor = Exception.class)`. Logic trừ số ghế diễn ra trước, sau đó gọi cổng thanh toán `PaymentGateway.charge()`. Khi cổng thanh toán ném ngoại lệ `PaymentFailedException` (ví dụ số tiền vượt hạn mức 1.000.000 đồng), Spring Framework sẽ tự động rollback toàn bộ giao dịch: số ghế đã trừ được hoàn nguyên về giá trị ban đầu và không có bản ghi booking nào được ghi vào CSDL. Ngoại lệ này được `GlobalExceptionHandler` chuyển đổi thành mã HTTP 402 với mã lỗi `PAYMENT_FAILED` đúng theo chuẩn `ApiError`. Em đã kiểm chứng bằng bài test `bookTicket_PaymentFailed_Rollback()`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

1. **Lớp `Pha1Test`**:
   - `getShowtimeById_Success`: `GET /api/showtimes/1` trả về 200 và đủ 6 trường đúng dữ liệu.
   - `getShowtimeById_NotFound`: `GET /api/showtimes/9999` trả 404 NOT_FOUND đúng định dạng lỗi.
   - `createCustomer_Success`: Tạo khách hàng hợp lệ trả 201, mặc định memberLevel là STANDARD.
   - `createCustomer_DuplicateEmail`: Trùng email trả 409 CONFLICT.
   - `createCustomer_ValidationFailed`: Dữ liệu vi phạm quy tắc trả 400 VALIDATION_FAILED kèm danh sách trường lỗi trong `details`.
   - `createCustomer_InvalidJson`: Body không phải JSON hợp lệ trả 400 BAD_REQUEST, không phát sinh 500.
   - `getCustomerById`: Xem chi tiết khách hàng đúng dữ liệu và trả 404 khi ID không tồn tại.
   - `listCustomers_Pagination`: Danh sách khách hàng phân trang đúng khung PageResponse.
   - `listCustomers_PageOutOfRange`: Trang vượt quá số trang hiện có trả 200 với mảng rỗng, `totalElements` vẫn đúng.
   - `listCustomers_InvalidParams`: Tham số phân trang âm, size ngoài 1..50 hoặc không phải số trả 400 BAD_REQUEST.
   - `testInternSqlExecution`: Thực thi trực tiếp các file SQL I1, I2, I3 trên CSDL H2.
   - `testReviewsConstraints`: Kiểm tra toàn diện bảng `reviews` (FK, CHECK rating 1..5, UNIQUE khách - phim).
   - `testFresherSqlExecution`: Thực thi trực tiếp các file SQL F1, F2, F3 trên CSDL H2.

2. **Lớp `Pha2Test`**:
   - `bookTicket_Success`: Đặt vé hợp lệ trả 201, trừ ghế suất chiếu, sinh mã paymentRef.
   - `bookTicket_ValidationFailed`: Thiếu trường hoặc quantity ngoài 1..10 trả 400 VALIDATION_FAILED.
   - `bookTicket_NotFound`: Khách hoặc suất chiếu không tồn tại trả 404 NOT_FOUND.
   - `bookTicket_NotEnoughSeats`: Suất chiếu không đủ ghế trả 409 NOT_ENOUGH_SEATS, dữ liệu không đổi.
   - `bookTicket_GoldDiscount`: Khách hạng GOLD được giảm 10% làm tròn xuống.
   - `bookTicket_PaymentFailed_Rollback`: Thanh toán lỗi (> 1.000.000 đồng) trả 402 PAYMENT_FAILED và rollback nguyên vẹn dữ liệu (số ghế giữ nguyên, không lưu vé).
   - `cancelBooking_Success`: Hủy vé CONFIRMED chuyển trạng thái sang CANCELLED và hoàn trả lại số ghế; hủy lần 2 báo 409 INVALID_STATE; vé không tồn tại báo 404.
   - `databaseConstraint_BlocksNegativeSeats`: Ràng buộc CSDL chặn không cho số ghế âm.
   - `concurrentBooking_NeverOversells`: Kiểm thử đa luồng đồng thời đặt vé vượt quá số ghế, chứng minh không bao giờ bán vượt hay âm ghế.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Cách thiết kế API đặt vé an toàn chống bán vượt số ghế khi nhiều người đặt cùng lúc | Dùng Khóa bi quan (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) trên suất chiếu kết hợp transaction rollback tự động | Giữ nguyên vì khóa bi quan ngăn chặn hoàn toàn dirty read/lost update giữa các luồng đồng thời, đã kiểm chứng bằng test `concurrentBooking_NeverOversells` |
| 2 | Cách hoàn tác dữ liệu khi `FakePaymentGateway` ném `PaymentFailedException` | Đặt `@Transactional(rollbackFor = Exception.class)` cho service và bắt ngoại lệ ở `GlobalExceptionHandler` trả HTTP 402 `PAYMENT_FAILED` | Giữ nguyên vì transaction rollback sẽ hoàn tác toàn bộ thao tác trừ ghế trước đó mà không cần viết code rollback thủ công, đã kiểm chứng bằng test `bookTicket_PaymentFailed_Rollback` |
| 3 | Triển khai phần nâng cao: Hủy vé (`/cancel`) và ràng buộc CSDL chặn số ghế âm | Viết endpoint `POST /api/bookings/{id}/cancel` kiểm tra trạng thái CONFIRMED, khóa suất chiếu và cộng lại ghế; thêm `CHECK (available_seats >= 0)` vào `schema.sql` | Giữ nguyên vì đáp ứng trọn vẹn cả tiêu chí điểm thưởng Junior+ DB-JA1, DB-JA3, BE-JA1 và chạy xanh toàn bộ test |

package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.booking.BookingCreateRequest;
import vn.rikkei.cinemabox.booking.BookingResponse;

@SpringBootTest
@AutoConfigureMockMvc
class Pha2Test {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ==================== 4.3.1 API Đặt vé ====================

    @Test
    @DisplayName("BE-J1, DB-J1: Đặt vé hợp lệ trả về 201, trừ ghế, có paymentRef")
    void bookTicket_Success() throws Exception {
        // Suất chiếu 9 (data.sql: price=80000, available_seats=100)
        int initialSeats = jdbcTemplate.queryForObject("SELECT available_seats FROM showtimes WHERE id = 9", Integer.class);

        BookingCreateRequest req = new BookingCreateRequest(2L, 9L, 2);
        MvcResult result = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").value(org.hamcrest.Matchers.startsWith("PAY-")))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andReturn();

        // Kiểm tra số ghế đã bị trừ đúng 2
        int remainingSeats = jdbcTemplate.queryForObject("SELECT available_seats FROM showtimes WHERE id = 9", Integer.class);
        assertEquals(initialSeats - 2, remainingSeats);
    }

    @Test
    @DisplayName("BE-J2: VALIDATION_FAILED khi thiếu trường hoặc quantity ngoài 1..10")
    void bookTicket_ValidationFailed() throws Exception {
        // Thiếu customerId, quantity = 0
        String json1 = """
                {
                    "showtimeId": 1,
                    "quantity": 0
                }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details").isArray());

        // quantity > 10
        String json2 = """
                {
                    "customerId": 1,
                    "showtimeId": 1,
                    "quantity": 11
                }
                """;
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json2))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));
    }

    @Test
    @DisplayName("BE-J3: 404 NOT_FOUND khi khách hoặc suất chiếu không tồn tại")
    void bookTicket_NotFound() throws Exception {
        // Khách không tồn tại
        BookingCreateRequest req1 = new BookingCreateRequest(9999L, 1L, 2);
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        // Suất chiếu không tồn tại
        BookingCreateRequest req2 = new BookingCreateRequest(1L, 9999L, 2);
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req2)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("BE-J4, DB-J2: 409 NOT_ENOUGH_SEATS khi không đủ ghế, dữ liệu không đổi")
    void bookTicket_NotEnoughSeats() throws Exception {
        // Suất chiếu 10 (data.sql: available_seats=0)
        BookingCreateRequest req = new BookingCreateRequest(1L, 10L, 1);
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));
    }

    @Test
    @DisplayName("BE-J5: Giảm 10% cho khách hạng GOLD (làm tròn xuống)")
    void bookTicket_GoldDiscount() throws Exception {
        // Khách 1 là GOLD (data.sql), suất chiếu 3 (price = 75000), đặt 1 vé
        // 75000 * 0.9 = 67500
        BookingCreateRequest req = new BookingCreateRequest(1L, 3L, 1);
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(67500));
    }

    @Test
    @DisplayName("BE-J6, Mục 4.3.3: Thanh toán bị từ chối (> 1.000.000) trả 402 PAYMENT_FAILED, hoàn tác dữ liệu")
    void bookTicket_PaymentFailed_Rollback() throws Exception {
        // Suất chiếu 2 (price = 100000, ban đầu còn ghế)
        int seatsBefore = jdbcTemplate.queryForObject("SELECT available_seats FROM showtimes WHERE id = 2", Integer.class);
        int confirmedBookingsBefore = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM bookings WHERE showtime_id = 2 AND status = 'CONFIRMED'", Integer.class);

        // Khách 2 đặt 10 vé suất 2 -> tổng tiền = 10 * 100000 = 1.000.000 đồng (chưa vượt hạn mức).
        // Đặt suất 1 (giá 120000) x 10 vé = 1.200.000 đồng -> VƯỢT HẠN MỨC 1.000.000 ĐỒNG
        int seatsShowtime1Before = jdbcTemplate.queryForObject("SELECT available_seats FROM showtimes WHERE id = 1", Integer.class);
        int confirmedBookingsShowtime1Before = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM bookings WHERE showtime_id = 1 AND status = 'CONFIRMED'", Integer.class);

        BookingCreateRequest req = new BookingCreateRequest(2L, 1L, 10);
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().is(402))
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        // Kiểm tra hoàn tác dữ liệu: số ghế giữ nguyên, không thêm vé CONFIRMED nào
        int seatsShowtime1After = jdbcTemplate.queryForObject("SELECT available_seats FROM showtimes WHERE id = 1", Integer.class);
        int confirmedBookingsShowtime1After = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM bookings WHERE showtime_id = 1 AND status = 'CONFIRMED'", Integer.class);

        assertEquals(seatsShowtime1Before, seatsShowtime1After, "Số ghế của suất chiếu phải được giữ nguyên khi thanh toán lỗi");
        assertEquals(confirmedBookingsShowtime1Before, confirmedBookingsShowtime1After, "Không được lưu vé CONFIRMED khi thanh toán lỗi");
    }

    // ==================== 4.3.4 Phần nâng cao ====================

    @Test
    @DisplayName("BE-JA1 (*), DB-JA3 (*): Hủy vé CONFIRMED trả lại ghế, đổi status sang CANCELLED")
    void cancelBooking_Success() throws Exception {
        // Lấy thông tin vé 1 (CONFIRMED, quantity = 2, showtime_id = 1)
        int seatsBefore = jdbcTemplate.queryForObject("SELECT available_seats FROM showtimes WHERE id = 1", Integer.class);

        mvc.perform(post("/api/bookings/1/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        // Kiểm tra số ghế đã được hoàn trả lại đúng 2 ghế
        int seatsAfter = jdbcTemplate.queryForObject("SELECT available_seats FROM showtimes WHERE id = 1", Integer.class);
        assertEquals(seatsBefore + 2, seatsAfter);

        // Hủy lại lần 2: vé không ở trạng thái CONFIRMED -> 409 INVALID_STATE
        mvc.perform(post("/api/bookings/1/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));

        // Hủy vé không tồn tại -> 404 NOT_FOUND
        mvc.perform(post("/api/bookings/9999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("DB-JA1 (*): Cơ sở dữ liệu tự chặn số ghế âm bằng CHECK constraint")
    void databaseConstraint_BlocksNegativeSeats() {
        assertThrows(Exception.class, () -> {
            jdbcTemplate.update("UPDATE showtimes SET available_seats = -1 WHERE id = 1");
        });
    }

    // ==================== 4.3.2 & 4.3.4c,d Test Đồng Thời (Concurrency) ====================

    @Test
    @DisplayName("DB-J3, DB-J4, DB-JA2 (*): Nhiều luồng đồng thời đặt vé - Không bao giờ bán vượt số ghế")
    void concurrentBooking_NeverOversells() throws Exception {
        // Tạo một suất chiếu mới chuyên để test đồng thời: 10 ghế
        jdbcTemplate.update("INSERT INTO showtimes (movie_id, room_id, start_time, price, available_seats) VALUES (1, 1, '2026-12-10 18:00:00', 50000, 10)");
        Long showtimeId = jdbcTemplate.queryForObject("SELECT MAX(id) FROM showtimes", Long.class);

        int initialSeats = 10;
        int threadCount = 10;
        int seatsPerBooking = 2; // Tổng cầu: 10 * 2 = 20 vé, trong khi chỉ có 10 ghế (tối đa 5 request thành công)

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        List<Callable<Integer>> tasks = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            tasks.add(() -> {
                try {
                    BookingCreateRequest req = new BookingCreateRequest(1L, showtimeId, seatsPerBooking);
                    MvcResult res = mvc.perform(post("/api/bookings")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(objectMapper.writeValueAsString(req)))
                            .andReturn();
                    return res.getResponse().getStatus();
                } catch (Exception e) {
                    return 500;
                }
            });
        }

        List<Future<Integer>> futures = executor.invokeAll(tasks);
        executor.shutdown();

        int successCount = 0;
        int conflictCount = 0;

        for (Future<Integer> f : futures) {
            int code = f.get();
            if (code == 201) successCount++;
            else if (code == 409) conflictCount++;
        }

        int remainingSeats = jdbcTemplate.queryForObject("SELECT available_seats FROM showtimes WHERE id = ?", Integer.class, showtimeId);
        int bookedTickets = jdbcTemplate.queryForObject("SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED'", Integer.class, showtimeId);

        // Bán chính xác 5 lượt thành công (5 * 2 = 10 ghế)
        assertEquals(5, successCount, "Đúng 5 lượt đặt vé thành công");
        assertEquals(5, conflictCount, "Đúng 5 lượt đặt vé bị từ chối vì hết ghế");
        assertEquals(0, remainingSeats, "Suất chiếu phải còn đúng 0 ghế");
        assertEquals(10, bookedTickets, "Tổng vé bán ra phải đúng 10");
        assertTrue(remainingSeats >= 0, "Số ghế còn lại không bao giờ được âm");
        assertEquals(initialSeats, remainingSeats + bookedTickets, "Số ghế ban đầu = số ghế còn lại + tổng vé CONFIRMED");
    }
}

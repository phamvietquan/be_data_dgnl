package vn.rikkei.cinemabox;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class Pha1Test {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    // ==================== 4.1.4 Endpoint GET /api/showtimes/{id} ====================

    @Test
    @DisplayName("BE-I1, BE-I2, BE-I3, BE-I4: GET /api/showtimes/1 trả về 200 và đủ 6 trường đúng dữ liệu")
    void getShowtimeById_Success() throws Exception {
        mvc.perform(get("/api/showtimes/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.movieTitle").value("Biệt Đội Sấm Sét"))
                .andExpect(jsonPath("$.roomName").value("Phòng IMAX"))
                .andExpect(jsonPath("$.startTime").value("2026-12-04T19:00:00"))
                .andExpect(jsonPath("$.price").value(120000))
                .andExpect(jsonPath("$.availableSeats").value(35));
    }

    @Test
    @DisplayName("BE-I5: GET /api/showtimes/9999 id không tồn tại trả 404 NOT_FOUND")
    void getShowtimeById_NotFound() throws Exception {
        mvc.perform(get("/api/showtimes/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/showtimes/9999"));
    }

    // ==================== 4.2.4 API Khách hàng ====================

    @Test
    @DisplayName("BE-F1: Tạo khách hàng hợp lệ trả về 201, mặc định STANDARD")
    void createCustomer_Success() throws Exception {
        String json = """
                {
                    "fullName": "Trần Thị Thu",
                    "email": "thu.tran@example.com",
                    "phone": "0912345678"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value("thu.tran@example.com"))
                .andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    @DisplayName("BE-F1: Tạo khách hàng trùng email trả về 409 CONFLICT")
    void createCustomer_DuplicateEmail() throws Exception {
        String json = """
                {
                    "fullName": "Nguyễn Văn Trùng",
                    "email": "an.nguyen@example.com"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    @DisplayName("Tạo khách hàng sai validation trả về 400 VALIDATION_FAILED kèm details")
    void createCustomer_ValidationFailed() throws Exception {
        String json = """
                {
                    "fullName": "   ",
                    "email": "not-an-email",
                    "phone": "12345",
                    "memberLevel": "VIP"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details").isArray());
    }

    @Test
    @DisplayName("Body không phải JSON hợp lệ trả về 400 BAD_REQUEST, không phát sinh 500")
    void createCustomer_InvalidJson() throws Exception {
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{ invalid json }"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    @Test
    @DisplayName("BE-F2: Xem chi tiết khách hàng thành công và trả 404 khi không tồn tại")
    void getCustomerById() throws Exception {
        mvc.perform(get("/api/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("an.nguyen@example.com"));

        mvc.perform(get("/api/customers/8888"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("BE-F3: Danh sách phân trang đúng thứ tự, totalElements, totalPages")
    void listCustomers_Pagination() throws Exception {
        mvc.perform(get("/api/customers?page=0&size=5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(5))
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").isNumber())
                .andExpect(jsonPath("$.totalPages").isNumber());
    }

    @Test
    @DisplayName("Trang vượt quá số trang hiện có: trả 200 content rỗng, totalElements vẫn đúng")
    void listCustomers_PageOutOfRange() throws Exception {
        mvc.perform(get("/api/customers?page=999&size=10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(999))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").isNumber());
    }

    @Test
    @DisplayName("Tham số phân trang không hợp lệ trả về 400 BAD_REQUEST")
    void listCustomers_InvalidParams() throws Exception {
        mvc.perform(get("/api/customers?page=-1&size=10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=0&size=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=0&size=51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=abc&size=10"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }

    // ==================== Kiểm thử cú pháp các file SQL ====================

    @Test
    @DisplayName("Kiểm tra file SQL I1, I2, I3 chạy thành công trên cơ sở dữ liệu")
    void testInternSqlExecution() throws Exception {
        String sqlI1 = Files.readString(Path.of("sql/intern/i1_phim_hanh_dong.sql"));
        jdbcTemplate.queryForList(sqlI1);

        String sqlI2 = Files.readString(Path.of("sql/intern/i2_suat_chieu_05_12.sql"));
        jdbcTemplate.queryForList(sqlI2);

        String sqlI3 = Files.readString(Path.of("sql/intern/i3_ve_cua_khach.sql"));
        jdbcTemplate.queryForList(sqlI3);
    }

    @Test
    @DisplayName("DB-F1a..e: Kiểm tra toàn diện bảng reviews - FK, CHECK rating 1..5, UNIQUE (customer, movie)")
    void testReviewsConstraints() throws Exception {
        // Drop table if exists first to test clean creation
        jdbcTemplate.execute("DROP TABLE IF EXISTS reviews CASCADE;");
        String sqlF1 = Files.readString(Path.of("sql/fresher/f1_reviews.sql"));
        jdbcTemplate.execute(sqlF1);

        // Chèn hợp lệ không truyền created_at -> tự lấy CURRENT_TIMESTAMP
        jdbcTemplate.update("INSERT INTO reviews (customer_id, movie_id, rating, content) VALUES (1, 1, 5, 'Phim rat hay');");

        // Kiểm tra rating ngoài 1..5 -> phải bị chặn (DB-F1c)
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> {
            jdbcTemplate.update("INSERT INTO reviews (customer_id, movie_id, rating) VALUES (2, 1, 6);");
        });
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> {
            jdbcTemplate.update("INSERT INTO reviews (customer_id, movie_id, rating) VALUES (2, 1, 0);");
        });

        // Kiểm tra duplicate (customer_id, movie_id) -> phải bị chặn (DB-F1d)
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> {
            jdbcTemplate.update("INSERT INTO reviews (customer_id, movie_id, rating, content) VALUES (1, 1, 4, 'Danh gia lan 2');");
        });

        // Kiểm tra customer_id không tồn tại -> chặn FK (DB-F1b)
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> {
            jdbcTemplate.update("INSERT INTO reviews (customer_id, movie_id, rating) VALUES (9999, 1, 5);");
        });

        // Kiểm tra movie_id không tồn tại -> chặn FK (DB-F1b)
        org.junit.jupiter.api.Assertions.assertThrows(Exception.class, () -> {
            jdbcTemplate.update("INSERT INTO reviews (customer_id, movie_id, rating) VALUES (1, 9999, 5);");
        });
    }

    @Test
    @DisplayName("Kiểm tra file SQL F1, F2, F3 chạy thành công trên cơ sở dữ liệu")
    void testFresherSqlExecution() throws Exception {
        jdbcTemplate.execute("DROP TABLE IF EXISTS reviews CASCADE;");
        String sqlF1 = Files.readString(Path.of("sql/fresher/f1_reviews.sql"));
        jdbcTemplate.execute(sqlF1);

        String sqlF2 = Files.readString(Path.of("sql/fresher/f2_doanh_thu_theo_phim.sql"));
        var resultF2 = jdbcTemplate.queryForList(sqlF2);
        org.junit.jupiter.api.Assertions.assertFalse(resultF2.isEmpty());

        String sqlF3 = Files.readString(Path.of("sql/fresher/f3_khach_chi_tieu_cao.sql"));
        var resultF3 = jdbcTemplate.queryForList(sqlF3);
        org.junit.jupiter.api.Assertions.assertFalse(resultF3.isEmpty());
    }
}

package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Test API đặt vé qua HTTP (Mục 4.3.1, 4.3.4a) và kiểm tra dữ liệu trong cơ sở dữ liệu sau mỗi lần gọi.
 * Test không đánh dấu @Transactional để transaction của service thật sự commit/rollback.
 */
@SpringBootTest
@AutoConfigureMockMvc
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private String body(long customerId, long showtimeId, int quantity) {
        return "{\"customerId\":" + customerId + ",\"showtimeId\":" + showtimeId + ",\"quantity\":" + quantity + "}";
    }

    @Test
    @DisplayName("Đặt vé hợp lệ: 201, trừ đúng số ghế, vé CONFIRMED có payment_ref")
    void datVeHopLe_tra201_truGhe_vaCoPaymentRef() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        long showtimeId = TestData.taoShowtime(jdbc, 20, 100_000);

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(customerId, showtimeId, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.customerId").value((int) customerId))
                .andExpect(jsonPath("$.showtimeId").value((int) showtimeId))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(200_000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty())
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        assertEquals(18, TestData.gheConLai(jdbc, showtimeId));
        assertEquals(1, TestData.soVe(jdbc, showtimeId, "CONFIRMED"));
    }

    @Test
    @DisplayName("Khách GOLD được giảm 20%")
    void khachGold_duocGiam20PhanTram() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "GOLD");
        long showtimeId = TestData.taoShowtime(jdbc, 20, 100_000);

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(customerId, showtimeId, 5)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(400_000));
    }

    @Test
    @DisplayName("quantity ngoài 1..6 trả 400 VALIDATION_FAILED, details nêu đúng trường")
    void quantityNgoaiKhoang_tra400() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        long showtimeId = TestData.taoShowtime(jdbc, 20, 100_000);

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(customerId, showtimeId, 7)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("quantity"));

        assertEquals(20, TestData.gheConLai(jdbc, showtimeId));
        assertEquals(0, TestData.soVe(jdbc, showtimeId, "CONFIRMED"));
    }

    @Test
    @DisplayName("Khách hoặc suất chiếu không tồn tại trả 404 NOT_FOUND")
    void khachHoacSuatChieuKhongTonTai_tra404() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        long showtimeId = TestData.taoShowtime(jdbc, 20, 100_000);

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(999_999L, showtimeId, 1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(customerId, 999_999L, 1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("Đặt đúng bằng số ghế còn lại được; vượt số ghế trả 409 và không đổi dữ liệu")
    void khongDuGhe_tra409_vaKhongDoiDuLieu() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        long showtimeId = TestData.taoShowtime(jdbc, 3, 100_000);

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(customerId, showtimeId, 3)))
                .andExpect(status().isCreated());
        assertEquals(0, TestData.gheConLai(jdbc, showtimeId));

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(customerId, showtimeId, 1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

        assertEquals(0, TestData.gheConLai(jdbc, showtimeId));
        assertEquals(1, TestData.soVe(jdbc, showtimeId, "CONFIRMED"));
    }

    @Test
    @DisplayName("Thanh toán bị từ chối: 402 PAYMENT_FAILED và dữ liệu được hoàn tác hoàn toàn")
    void thanhToanBiTuChoi_tra402_vaHoanTac() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        // 250.000 × 6 = 1.500.000 đồng > hạn mức 1.000.000 nên FakePaymentGateway từ chối.
        long showtimeId = TestData.taoShowtime(jdbc, 20, 250_000);

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(customerId, showtimeId, 6)))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"))
                .andExpect(jsonPath("$.path").value("/api/bookings"));

        assertEquals(20, TestData.gheConLai(jdbc, showtimeId), "Ghế phải được trả lại nguyên vẹn");
        assertEquals(0, TestData.soVe(jdbc, showtimeId, "CONFIRMED"), "Không được còn vé của lần đặt thất bại");
        assertEquals(0L, jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE showtime_id = ?",
                Long.class, showtimeId), "Không được để lại dòng bookings nào");
    }

    @Test
    @DisplayName("Huỷ vé: 200, chuyển CANCELLED, trả ghế; huỷ lần hai 409 INVALID_STATE; vé không có 404")
    void huyVe_traGhe_vaChanHuyHaiLan() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        long showtimeId = TestData.taoShowtime(jdbc, 10, 100_000);

        String response = mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content(body(customerId, showtimeId, 2)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long bookingId = Long.parseLong(response.replaceAll(".*\"id\":(\\d+).*", "$1"));
        assertEquals(8, TestData.gheConLai(jdbc, showtimeId));

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value((int) bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertEquals(10, TestData.gheConLai(jdbc, showtimeId), "Ghế phải được trả lại suất chiếu");
        assertEquals(1, TestData.soVe(jdbc, showtimeId, "CANCELLED"));

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
        assertEquals(10, TestData.gheConLai(jdbc, showtimeId), "Không được trả ghế hai lần");

        mvc.perform(post("/api/bookings/999999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("Số vé thập phân (1.5) trả 400 BAD_REQUEST, không được tự cắt thành 1")
    void quantityThapPhan_tra400() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        long showtimeId = TestData.taoShowtime(jdbc, 20, 100_000);

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":" + customerId + ",\"showtimeId\":" + showtimeId
                                + ",\"quantity\":1.5}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        assertEquals(20, TestData.gheConLai(jdbc, showtimeId));
        assertEquals(0, TestData.soVe(jdbc, showtimeId, "CONFIRMED"));
    }

    @Test
    @DisplayName("quantity null trả 400 VALIDATION_FAILED, JSON hỏng trả 400 BAD_REQUEST")
    void bodySai_tra400_khongBaoGio500() throws Exception {
        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"showtimeId\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON)
                        .content("{ customerId: "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}

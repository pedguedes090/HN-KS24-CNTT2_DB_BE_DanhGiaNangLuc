package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.rikkei.cinemabox.booking.BookingService;
import vn.rikkei.cinemabox.booking.CreateBookingRequest;
import vn.rikkei.cinemabox.booking.NotEnoughSeatsException;
import vn.rikkei.cinemabox.payment.PaymentFailedException;

/**
 * Test đồng thời cho API đặt vé (Mục 4.3.2, 4.3.4c, 4.3.4d).
 * Mỗi luồng gọi thẳng BookingService nên mỗi lần đặt vé là một transaction riêng, đúng như khi
 * hàng trăm người bấm đặt cùng lúc.
 */
@SpringBootTest
class BookingConcurrencyTest {

    private static final String OK = "OK";
    private static final String HET_GHE = "HET_GHE";
    private static final String THANH_TOAN_LOI = "THANH_TOAN_LOI";

    @Autowired
    private BookingService bookingService;

    @Autowired
    private JdbcTemplate jdbc;

    private List<String> chayDongThoi(int soLuong, IntFunction<String> viec) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(soLuong);
        CountDownLatch batDau = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        for (int i = 0; i < soLuong; i++) {
            final int chiSo = i;
            futures.add(pool.submit(() -> {
                batDau.await();
                return viec.apply(chiSo);
            }));
        }
        batDau.countDown();
        List<String> ketQua = new ArrayList<>();
        for (Future<String> f : futures) {
            ketQua.add(f.get(120, TimeUnit.SECONDS));
        }
        pool.shutdown();
        pool.awaitTermination(10, TimeUnit.SECONDS);
        return ketQua;
    }

    private String datVe(long customerId, long showtimeId, int quantity) {
        try {
            bookingService.create(new CreateBookingRequest(customerId, showtimeId, quantity));
            return OK;
        } catch (NotEnoughSeatsException e) {
            return HET_GHE;
        } catch (PaymentFailedException e) {
            return THANH_TOAN_LOI;
        }
    }

    @Test
    @DisplayName("20 luồng cùng đặt một suất 5 ghế: bán đúng 5 vé, không vượt, không từ chối nhầm")
    void nhieuLuongCungMotSuat_khongBanVuot() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        long showtimeId = TestData.taoShowtime(jdbc, 5, 100_000);

        List<String> ketQua = chayDongThoi(20, i -> datVe(customerId, showtimeId, 1));

        assertEquals(5, ketQua.stream().filter(OK::equals).count(), "Phải bán đúng 5 vé");
        assertEquals(15, ketQua.stream().filter(HET_GHE::equals).count(), "Còn lại phải nhận 409");
        assertEquals(0, TestData.gheConLai(jdbc, showtimeId));
        assertEquals(5, TestData.soVe(jdbc, showtimeId, "CONFIRMED"));
        assertEquals(5L, TestData.tongVe(jdbc, showtimeId, "CONFIRMED"));
        assertEquals(0L, TestData.veConfirmedThieuPaymentRef(jdbc, showtimeId));
    }

    @Test
    @DisplayName("Hai suất chiếu bị đặt đồng thời: suất nào cũng đúng số ghế, số ghế khớp số vé")
    void nhieuLuongHaiSuat_moiSuatDungSoGhe() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        long suatA = TestData.taoShowtime(jdbc, 4, 100_000);
        long suatB = TestData.taoShowtime(jdbc, 6, 100_000);

        List<String> ketQua = chayDongThoi(20, i -> datVe(customerId, i % 2 == 0 ? suatA : suatB, 1));

        assertEquals(4, TestData.soVe(jdbc, suatA, "CONFIRMED"));
        assertEquals(6, TestData.soVe(jdbc, suatB, "CONFIRMED"));
        assertEquals(0, TestData.gheConLai(jdbc, suatA));
        assertEquals(0, TestData.gheConLai(jdbc, suatB));
        assertEquals(10, ketQua.stream().filter(OK::equals).count());
        assertEquals(10, ketQua.stream().filter(HET_GHE::equals).count());
    }

    @Test
    @DisplayName("Đồng thời lẫn thanh toán lỗi: mã trả về đúng, ghế và vé vẫn khớp nhau")
    void dongThoiLanThanhToanLoi_duLieuVanDung() throws Exception {
        long customerId = TestData.taoKhachHang(jdbc, "STANDARD");
        // Giá 200.000: 1 vé = 200.000 (thành công), 6 vé = 1.200.000 > hạn mức (bị từ chối).
        int gheBanDau = 100;
        long showtimeId = TestData.taoShowtime(jdbc, gheBanDau, 200_000);

        List<String> ketQua = chayDongThoi(10, i -> datVe(customerId, showtimeId, i % 2 == 0 ? 1 : 6));

        assertEquals(5, ketQua.stream().filter(OK::equals).count(), "5 request 1 vé phải thành công");
        assertEquals(5, ketQua.stream().filter(THANH_TOAN_LOI::equals).count(), "5 request 6 vé phải bị từ chối");
        assertEquals(0, ketQua.stream().filter(HET_GHE::equals).count(), "Không được từ chối nhầm vì còn đủ ghế");

        int conLai = TestData.gheConLai(jdbc, showtimeId);
        long veDaBan = TestData.tongVe(jdbc, showtimeId, "CONFIRMED");
        assertTrue(conLai >= 0, "available_seats không bao giờ âm");
        assertEquals(5, TestData.soVe(jdbc, showtimeId, "CONFIRMED"));
        assertEquals(5L, veDaBan);
        assertEquals(gheBanDau, conLai + (int) veDaBan, "Ghế ban đầu = ghế còn lại + vé CONFIRMED đã bán");
        assertEquals(0L, TestData.veConfirmedThieuPaymentRef(jdbc, showtimeId),
                "Mọi vé CONFIRMED đều phải có payment_ref");
    }
}

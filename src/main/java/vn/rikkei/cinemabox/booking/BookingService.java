package vn.rikkei.cinemabox.booking;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Đặt vé an toàn khi nhiều người bấm cùng lúc (Mục 4.3).
 *
 * <p>Cách chống bán vượt số ghế: không đọc available_seats lên Java rồi trừ, mà giữ ghế bằng
 * một câu UPDATE có điều kiện ngay trong cơ sở dữ liệu
 * ({@link ShowtimeRepository#reserveSeats}) — <code>available_seats = available_seats - q
 * WHERE id = ? AND available_seats &gt;= q</code>. Cơ sở dữ liệu khoá dòng showtimes khi UPDATE
 * nên các request đồng thời xếp hàng; điều kiện được kiểm tra trên giá trị mới nhất, nên tổng
 * số ghế bán ra không bao giờ vượt số ghế ban đầu và available_seats không bao giờ âm.
 *
 * <p>Cách hoàn tác khi thanh toán lỗi: giữ ghế, gọi cổng thanh toán, ghi vé — cả ba nằm trong
 * MỘT transaction. PaymentGateway.charge ném PaymentFailedException (RuntimeException) nên
 * transaction rollback: phần trừ ghế và vé vừa ghi đều bị huỷ, dữ liệu về đúng như trước khi gọi.
 * Không cần code bù trừ thủ công, và cũng không có khoảng thời gian nào dữ liệu ở trạng thái nửa vời.
 */
@Service
public class BookingService {

    static final String CONFIRMED = "CONFIRMED";
    static final String CANCELLED = "CANCELLED";
    static final String GOLD = "GOLD";

    /** Khách GOLD được giảm 20% (Mục 4.3.1 quy tắc 4). */
    private static final int GOLD_DISCOUNT_PERCENT = 20;

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PaymentGateway paymentGateway;

    public BookingService(BookingRepository bookingRepository,
                          CustomerRepository customerRepository,
                          ShowtimeRepository showtimeRepository,
                          PaymentGateway paymentGateway) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.paymentGateway = paymentGateway;
    }

    /** POST /api/bookings (Mục 4.3.1). */
    @Transactional
    public BookingResponse create(CreateBookingRequest request) {
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + request.customerId()));
        Showtime showtime = showtimeRepository.findById(request.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy suất chiếu id=" + request.showtimeId()));

        // Bước 1: giữ ghế nguyên tử. 0 dòng nghĩa là không còn đủ ghế -> 409, chưa có gì bị thay đổi.
        int reserved = showtimeRepository.reserveSeats(showtime.getId(), request.quantity());
        if (reserved == 0) {
            throw new NotEnoughSeatsException("Suất chiếu id=" + request.showtimeId()
                    + " không còn đủ " + request.quantity() + " ghế");
        }

        // Bước 2: tính tiền (GOLD giảm 20%, làm tròn xuống) rồi thanh toán.
        // Cổng từ chối -> PaymentFailedException -> rollback cả bước 1 (ghế được trả lại).
        long totalAmount = totalAmount(showtime.getPrice(), request.quantity(), customer.getMemberLevel());
        String paymentRef = paymentGateway.charge(customer.getId(), totalAmount);

        // Bước 3: ghi vé CONFIRMED kèm mã giao dịch, cùng transaction với bước 1.
        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(request.quantity());
        booking.setTotalAmount(totalAmount);
        booking.setStatus(CONFIRMED);
        booking.setPaymentRef(paymentRef);
        booking.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));

        return BookingResponse.from(bookingRepository.save(booking));
    }

    /** POST /api/bookings/{id}/cancel (Mục 4.3.4a): huỷ vé CONFIRMED và trả ghế về suất chiếu. */
    @Transactional
    public BookingResponse cancel(Long id) {
        // Khoá dòng vé: hai request huỷ cùng lúc thì request sau thấy CANCELLED và nhận 409,
        // nhờ vậy ghế chỉ được trả lại đúng một lần.
        Booking booking = bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));

        if (!CONFIRMED.equals(booking.getStatus())) {
            throw new InvalidStateException("Vé id=" + id + " đang ở trạng thái " + booking.getStatus()
                    + ", chỉ huỷ được vé CONFIRMED");
        }

        booking.setStatus(CANCELLED);
        showtimeRepository.releaseSeats(booking.getShowtime().getId(), booking.getQuantity());
        return BookingResponse.from(booking);
    }

    /**
     * totalAmount = giá vé × số vé; khách GOLD giảm 20%, làm tròn xuống tới đồng.
     * Phép chia nguyên trên số dương chính là làm tròn xuống.
     */
    static long totalAmount(long price, int quantity, String memberLevel) {
        long base = price * quantity;
        if (GOLD.equalsIgnoreCase(memberLevel)) {
            return base * (100 - GOLD_DISCOUNT_PERCENT) / 100;
        }
        return base;
    }
}

package vn.rikkei.cinemabox.booking;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    long countByShowtimeIdAndStatus(Long showtimeId, String status);

    /**
     * Đọc vé kèm khoá ghi trên dòng bookings: hai request huỷ cùng một vé sẽ xếp hàng,
     * request sau thấy status đã là CANCELLED nên trả 409 INVALID_STATE chứ không trả ghế hai lần.
     * JOIN FETCH để lấy được customer và showtime bên trong transaction (open-in-view=false).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM Booking b JOIN FETCH b.customer JOIN FETCH b.showtime WHERE b.id = :id")
    Optional<Booking> findByIdForUpdate(@Param("id") Long id);
}

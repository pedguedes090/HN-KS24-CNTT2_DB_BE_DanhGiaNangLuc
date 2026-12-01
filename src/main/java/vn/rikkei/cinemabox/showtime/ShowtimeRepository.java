package vn.rikkei.cinemabox.showtime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {

    long countByRoomId(Long roomId);

    /**
     * Giữ ghế bằng MỘT câu UPDATE có điều kiện, thực hiện ngay trong cơ sở dữ liệu.
     *
     * H2 (và MySQL) khoá dòng showtimes trong lúc UPDATE nên các request đồng thời được xếp hàng;
     * điều kiện available_seats >= :quantity được kiểm tra trên giá trị mới nhất, nên không bao giờ
     * bán vượt số ghế và available_seats không bao giờ âm.
     *
     * @return số dòng cập nhật được: 1 = giữ ghế thành công, 0 = không còn đủ ghế
     */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE showtimes SET available_seats = available_seats - :quantity "
            + "WHERE id = :id AND available_seats >= :quantity", nativeQuery = true)
    int reserveSeats(@Param("id") Long id, @Param("quantity") int quantity);

    /** Trả ghế về suất chiếu (huỷ vé, hoặc hoàn tác khi thanh toán lỗi). */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE showtimes SET available_seats = available_seats + :quantity WHERE id = :id",
            nativeQuery = true)
    int releaseSeats(@Param("id") Long id, @Param("quantity") int quantity);
}

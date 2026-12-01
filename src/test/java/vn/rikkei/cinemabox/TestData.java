package vn.rikkei.cinemabox;

import java.sql.Date;
import java.sql.Timestamp;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Dữ liệu tự tạo cho test: mỗi lần gọi sinh một phim/phòng/suất chiếu mới với tên duy nhất,
 * nên test không phụ thuộc id hay số dòng của data.sql và chạy lại nhiều lần vẫn đúng.
 */
final class TestData {

    private TestData() {
    }

    static long taoKhachHang(JdbcTemplate jdbc, String memberLevel) {
        String email = "test-" + UUID.randomUUID() + "@example.com";
        jdbc.update("INSERT INTO customers (full_name, email, phone, member_level) VALUES (?, ?, ?, ?)",
                "Khách Test", email, "0900000000", memberLevel);
        return jdbc.queryForObject("SELECT id FROM customers WHERE email = ?", Long.class, email);
    }

    /** Tạo suất chiếu có đúng {@code seats} ghế trống, giá một vé {@code price} đồng. */
    static long taoShowtime(JdbcTemplate jdbc, int seats, long price) {
        String tag = UUID.randomUUID().toString().substring(0, 8);

        String title = "Phim Test " + tag;
        jdbc.update("INSERT INTO movies (title, genre, duration_min, age_rating, release_date) VALUES (?, ?, ?, ?, ?)",
                title, "ACTION", 90, "P", Date.valueOf("2026-12-01"));
        long movieId = jdbc.queryForObject("SELECT id FROM movies WHERE title = ?", Long.class, title);

        String roomName = "Phòng Test " + tag;
        jdbc.update("INSERT INTO rooms (name, total_seats) VALUES (?, ?)", roomName, 200);
        long roomId = jdbc.queryForObject("SELECT id FROM rooms WHERE name = ?", Long.class, roomName);

        jdbc.update("INSERT INTO showtimes (movie_id, room_id, start_time, price, available_seats) VALUES (?, ?, ?, ?, ?)",
                movieId, roomId, Timestamp.valueOf("2026-12-10 19:00:00"), price, seats);
        return jdbc.queryForObject("SELECT id FROM showtimes WHERE movie_id = ?", Long.class, movieId);
    }

    static int gheConLai(JdbcTemplate jdbc, long showtimeId) {
        return jdbc.queryForObject("SELECT available_seats FROM showtimes WHERE id = ?", Integer.class, showtimeId);
    }

    static long soVe(JdbcTemplate jdbc, long showtimeId, String status) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE showtime_id = ? AND status = ?",
                Long.class, showtimeId, status);
    }

    static long tongVe(JdbcTemplate jdbc, long showtimeId, String status) {
        Long total = jdbc.queryForObject(
                "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = ?",
                Long.class, showtimeId, status);
        return total == null ? 0 : total;
    }

    static long veConfirmedThieuPaymentRef(JdbcTemplate jdbc, long showtimeId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED' "
                + "AND payment_ref IS NULL", Long.class, showtimeId);
    }
}

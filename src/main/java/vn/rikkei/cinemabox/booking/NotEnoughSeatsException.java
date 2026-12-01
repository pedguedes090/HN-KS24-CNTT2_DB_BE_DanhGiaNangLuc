package vn.rikkei.cinemabox.booking;

/**
 * Suất chiếu không còn đủ ghế. GlobalExceptionHandler chuyển thành 409 NOT_ENOUGH_SEATS.
 * Ném ra bên trong transaction nên toàn bộ thay đổi của lần đặt vé được hoàn tác.
 */
public class NotEnoughSeatsException extends RuntimeException {

    public NotEnoughSeatsException(String message) {
        super(message);
    }
}

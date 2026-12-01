package vn.rikkei.cinemabox.common;

/** Tham số hoặc yêu cầu không hợp lệ. GlobalExceptionHandler chuyển thành 400 BAD_REQUEST. */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}

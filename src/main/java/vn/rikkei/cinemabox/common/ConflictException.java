package vn.rikkei.cinemabox.common;

/** Dữ liệu đã tồn tại (ví dụ email khách hàng trùng). GlobalExceptionHandler chuyển thành 409 CONFLICT. */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}

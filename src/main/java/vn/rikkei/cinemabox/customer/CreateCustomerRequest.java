package vn.rikkei.cinemabox.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body của POST /api/customers.
 *
 * Khoảng trắng đầu cuối được cắt ngay trong compact constructor, TRƯỚC khi Bean Validation
 * chạy, nên @Size(min = 2) tính trên chuỗi đã trim đúng như đề yêu cầu (" A " bị từ chối).
 */
public record CreateCustomerRequest(
        @NotBlank(message = "Họ tên không được để trống")
        @Size(min = 2, max = 80, message = "Họ tên phải có từ 2 đến 80 ký tự")
        String fullName,

        @NotBlank(message = "Email không được để trống")
        @Email(message = "Email không đúng định dạng")
        @Size(max = 150, message = "Email tối đa 150 ký tự")
        String email,

        @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại phải gồm đúng 10 chữ số và bắt đầu bằng 0")
        String phone,

        @Pattern(regexp = "STANDARD|GOLD", message = "Hạng thành viên chỉ nhận STANDARD hoặc GOLD")
        String memberLevel) {

    public CreateCustomerRequest {
        fullName = fullName == null ? null : fullName.trim();
        email = email == null ? null : email.trim();
        phone = phone == null ? null : phone.trim();
        // Chỉ KHÔNG GỬI trường (null) mới mặc định STANDARD. Gửi chuỗi rỗng hoặc toàn khoảng trắng là
        // giá trị sai kiểu quy định, phải để @Pattern bắt và trả 400 chứ không được coi như bỏ trống.
        memberLevel = memberLevel == null ? null : memberLevel.trim();
    }
}

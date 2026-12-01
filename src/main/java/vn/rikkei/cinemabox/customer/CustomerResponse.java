package vn.rikkei.cinemabox.customer;

import java.time.LocalDateTime;

/** DTO trả ra cho mọi endpoint khách hàng. Không trả entity trực tiếp. */
public record CustomerResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        String memberLevel,
        LocalDateTime createdAt) {

    public static CustomerResponse from(Customer customer) {
        return new CustomerResponse(
                customer.getId(),
                customer.getFullName(),
                customer.getEmail(),
                customer.getPhone(),
                customer.getMemberLevel(),
                customer.getCreatedAt());
    }
}

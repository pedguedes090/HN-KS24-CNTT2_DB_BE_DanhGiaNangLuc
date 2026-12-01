package vn.rikkei.cinemabox.customer;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.BadRequestException;
import vn.rikkei.cinemabox.common.ConflictException;
import vn.rikkei.cinemabox.common.PageResponse;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;

/**
 * Tầng service của API khách hàng (Mục 4.2.4): xử lý trong transaction, chuyển entity sang DTO,
 * ném exception để GlobalExceptionHandler trả đúng mã lỗi chung.
 */
@Service
@Transactional(readOnly = true)
public class CustomerService {

    static final int MIN_SIZE = 1;
    static final int MAX_SIZE = 30;
    static final int DEFAULT_SIZE = 8;

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    /** POST /api/customers – tạo khách hàng, email trùng trả 409. */
    @Transactional
    public CustomerResponse create(CreateCustomerRequest request) {
        String email = request.email();
        if (customerRepository.existsByEmail(email)) {
            throw new ConflictException("Email đã tồn tại: " + email);
        }

        Customer customer = new Customer();
        customer.setFullName(request.fullName());
        customer.setEmail(email);
        customer.setPhone(request.phone());
        customer.setMemberLevel(request.memberLevel() == null ? "STANDARD" : request.memberLevel());
        customer.setCreatedAt(LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS));

        try {
            // flush ngay để ràng buộc UNIQUE của cơ sở dữ liệu lên tiếng trong transaction này,
            // hai request cùng email gửi song song vẫn chỉ một bản ghi được tạo.
            return CustomerResponse.from(customerRepository.saveAndFlush(customer));
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Email đã tồn tại: " + email);
        }
    }

    /** GET /api/customers/{id}. */
    public CustomerResponse getById(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + id));
        return CustomerResponse.from(customer);
    }

    /** GET /api/customers?page=&size= – sắp xếp theo email tăng dần, kiểm tra tham số phân trang. */
    public PageResponse<CustomerResponse> list(int page, int size) {
        if (page < 0) {
            throw new BadRequestException("page phải lớn hơn hoặc bằng 0");
        }
        if (size < MIN_SIZE || size > MAX_SIZE) {
            throw new BadRequestException("size phải nằm trong khoảng " + MIN_SIZE + " đến " + MAX_SIZE);
        }

        Page<Customer> result = customerRepository.findAll(
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "email")));
        return PageResponse.from(result.map(CustomerResponse::from));
    }
}

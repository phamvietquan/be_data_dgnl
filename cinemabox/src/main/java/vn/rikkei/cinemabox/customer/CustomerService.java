package vn.rikkei.cinemabox.customer;

import java.time.LocalDateTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.BadRequestException;
import vn.rikkei.cinemabox.common.ConflictException;
import vn.rikkei.cinemabox.common.PageResponse;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;

@Service
@Transactional(readOnly = true)
public class CustomerService {

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Transactional
    public CustomerResponse create(CustomerCreateRequest req) {
        String email = req.email().trim();
        if (customerRepository.existsByEmail(email)) {
            throw new ConflictException("Email đã tồn tại trong hệ thống: " + email);
        }

        Customer customer = new Customer();
        customer.setFullName(req.fullName().trim());
        customer.setEmail(email);
        customer.setPhone((req.phone() == null || req.phone().isBlank()) ? null : req.phone().trim());
        customer.setMemberLevel((req.memberLevel() == null || req.memberLevel().isBlank()) ? "STANDARD" : req.memberLevel().trim());
        customer.setCreatedAt(LocalDateTime.now());

        Customer saved = customerRepository.save(customer);
        return CustomerResponse.from(saved);
    }

    public CustomerResponse getById(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + id));
        return CustomerResponse.from(customer);
    }

    public PageResponse<CustomerResponse> list(int page, int size) {
        if (page < 0 || size < 1 || size > 50) {
            throw new BadRequestException("Tham số page phải >= 0 và size từ 1 đến 50");
        }

        PageRequest pageRequest = PageRequest.of(page, size, Sort.by("id").ascending());
        Page<Customer> pageResult = customerRepository.findAll(pageRequest);
        return PageResponse.from(pageResult.map(CustomerResponse::from));
    }
}

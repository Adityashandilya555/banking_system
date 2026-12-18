package com.bank.service;

import com.bank.domain.*;
import com.bank.dto.Dtos.RegisterRequest;
import com.bank.repo.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Service
public class CustomerService {
    private final CustomerRepository customers;
    private final UserRepository users;
    private final PasswordEncoder encoder;

    public CustomerService(CustomerRepository customers, UserRepository users, PasswordEncoder encoder) {
        this.customers = customers; this.users = users; this.encoder = encoder;
    }

    /** Onboards a customer and creates their login in one transaction. */
    @Transactional
    public AppUser register(RegisterRequest r) {
        // BCrypt reads at most 72 bytes and throws on more; accented letters and emoji take 2 to 4 bytes each
        if (r.password().getBytes(StandardCharsets.UTF_8).length > 72)
            throw BusinessException.badRequest("password: too long, use fewer accented letters or emoji (72 bytes at most)");
        if (users.existsByUsername(r.username())) throw BusinessException.conflict("Username already taken");
        if (customers.existsByEmailIgnoreCase(r.email())) throw BusinessException.conflict("Email already registered");
        String phone = r.phone() == null || r.phone().isBlank() ? null : r.phone().trim(); // optional
        Customer c = customers.save(new Customer(r.fullName().trim(), r.email().trim().toLowerCase(), phone));
        return users.save(new AppUser(r.username(), encoder.encode(r.password()), Enums.Role.CUSTOMER, c));
    }

    @Transactional(readOnly = true)
    public List<Customer> all() { return customers.findAll(); }

    @Transactional(readOnly = true)
    public Customer get(Long id) {
        return customers.findById(id).orElseThrow(() -> BusinessException.notFound("Customer not found"));
    }
}

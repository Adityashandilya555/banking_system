package com.bank.web;

import com.bank.domain.AppUser;
import com.bank.dto.Dtos.*;
import com.bank.repo.UserRepository;
import com.bank.security.*;
import com.bank.service.*;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final CustomerService customers;

    public AuthController(UserRepository users, PasswordEncoder encoder, JwtService jwt, CustomerService customers) {
        this.users = users; this.encoder = encoder; this.jwt = jwt; this.customers = customers;
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest r) {
        AppUser u = users.findByUsername(r.username())
                .filter(x -> encoder.matches(r.password(), x.getPasswordHash()))
                .orElseThrow(() -> new BusinessException(HttpStatus.UNAUTHORIZED, "Invalid username or password"));
        return respond(u);
    }

    /** Customer onboarding: creates the customer profile + login. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest r) {
        return respond(customers.register(r));
    }

    private AuthResponse respond(AppUser u) {
        Long cid = u.getCustomer() == null ? null : u.getCustomer().getId();
        BankPrincipal p = new BankPrincipal(u.getId(), u.getUsername(), u.getRole().name(), cid);
        return new AuthResponse(jwt.issue(p), u.getUsername(), u.getRole().name(), cid);
    }
}

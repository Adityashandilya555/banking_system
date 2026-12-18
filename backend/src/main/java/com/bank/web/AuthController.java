package com.bank.web;

import com.bank.domain.AppUser;
import com.bank.dto.Dtos.*;
import com.bank.repo.UserRepository;
import com.bank.security.*;
import com.bank.service.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final CustomerService customers;
    private final LoginThrottle throttle;
    private final String dummyHash; // compared when the username doesn't exist, so both paths take as long

    static final int MAX_FAILS_PER_USER = 5, MAX_FAILS_PER_IP = 20, MAX_SIGNUPS_PER_IP = 20; // per 15 minutes

    public AuthController(UserRepository users, PasswordEncoder encoder, JwtService jwt, CustomerService customers, LoginThrottle throttle) {
        this.users = users; this.encoder = encoder; this.jwt = jwt; this.customers = customers; this.throttle = throttle;
        this.dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest r, HttpServletRequest req) {
        String ip = "ip:" + req.getRemoteAddr(), user = "user:" + r.username().trim().toLowerCase();
        // counted before the password is compared, so parallel guesses can't all pass the limit; a wrong one stays counted
        throttle.acquire(ip, MAX_FAILS_PER_IP);
        try { throttle.acquire(user, MAX_FAILS_PER_USER); }
        catch (BusinessException e) { throttle.release(ip); throw e; }
        Optional<AppUser> u = users.findByUsername(r.username());
        boolean ok = encoder.matches(r.password(), u.map(AppUser::getPasswordHash).orElse(dummyHash)) && u.isPresent();
        if (!ok) throw new BusinessException(HttpStatus.UNAUTHORIZED, "Invalid username or password");
        throttle.clear(user);
        throttle.release(ip); // only this attempt: signing in to your own account mustn't reset an attacker's budget
        return respond(u.get());
    }

    /** Customer onboarding: creates the customer profile + login. Rate-limited per IP to slow account probing. */
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public AuthResponse register(@Valid @RequestBody RegisterRequest r, HttpServletRequest req) {
        String ip = "signup-ip:" + req.getRemoteAddr();
        throttle.acquire(ip, MAX_SIGNUPS_PER_IP);
        return respond(customers.register(r));
    }

    /** Ends the session on the server: the bearer token is rejected from now on. Always 204, even for a dead token. */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestHeader(value = "Authorization", required = false) String authorization) {
        if (authorization != null && authorization.startsWith("Bearer ")) jwt.revoke(authorization.substring(7));
    }

    private AuthResponse respond(AppUser u) {
        Long cid = u.getCustomer() == null ? null : u.getCustomer().getId();
        BankPrincipal p = new BankPrincipal(u.getId(), u.getUsername(), u.getRole().name(), cid);
        return new AuthResponse(jwt.issue(p), u.getUsername(), u.getRole().name(), cid);
    }
}

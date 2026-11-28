package com.bank.config;

import com.bank.domain.AppUser;
import com.bank.domain.Enums;
import com.bank.repo.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Creates the bootstrap admin login on first start (credentials from app.admin.*, no defaults).
 * The admin's password always follows ADMIN_PASSWORD: change it there and restart. This also moves an admin
 * still on the old public default to the configured password.
 */
@Component
public class AdminSeeder implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);
    static final String OLD_DEFAULT = "admin123";

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String username, password;

    public AdminSeeder(UserRepository users, PasswordEncoder encoder,
                       @Value("${app.admin.username}") String username, @Value("${app.admin.password}") String password) {
        if (password.length() < 12 || password.equals(OLD_DEFAULT))
            throw new IllegalStateException("ADMIN_PASSWORD must be at least 12 characters and not the old default.");
        this.users = users; this.encoder = encoder; this.username = username; this.password = password;
    }

    @Override
    public void run(String... args) {
        users.findByUsername(username).ifPresentOrElse(admin -> {
            if (!encoder.matches(password, admin.getPasswordHash())) {
                admin.setPasswordHash(encoder.encode(password));
                users.save(admin);
                log.warn("Admin '{}' password updated to match ADMIN_PASSWORD.", username);
            }
        }, () -> users.save(new AppUser(username, encoder.encode(password), Enums.Role.ADMIN, null)));
    }
}

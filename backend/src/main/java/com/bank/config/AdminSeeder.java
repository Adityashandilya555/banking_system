package com.bank.config;

import com.bank.domain.AppUser;
import com.bank.domain.Enums;
import com.bank.repo.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Creates the bootstrap admin login on first start (credentials from app.admin.*). */
@Component
public class AdminSeeder implements CommandLineRunner {
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String username, password;

    public AdminSeeder(UserRepository users, PasswordEncoder encoder,
                       @Value("${app.admin.username}") String username, @Value("${app.admin.password}") String password) {
        this.users = users; this.encoder = encoder; this.username = username; this.password = password;
    }

    @Override
    public void run(String... args) {
        if (!users.existsByUsername(username))
            users.save(new AppUser(username, encoder.encode(password), Enums.Role.ADMIN, null));
    }
}

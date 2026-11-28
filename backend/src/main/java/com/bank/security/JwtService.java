package com.bank.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

@Service
public class JwtService {
    private final SecretKey key;
    private final long expiryMinutes;

    public JwtService(@Value("${app.jwt.secret}") String secret, @Value("${app.jwt.expiry-minutes}") long expiryMinutes) {
        // The old built-in default is public in git history: a token signed with it must never verify.
        if (secret.startsWith("change-me-this-is-a-dev-only-secret"))
            throw new IllegalStateException("JWT_SECRET is the old public default. Set a new random value of 32+ bytes.");
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)); // throws WeakKeyException under 32 bytes
        this.expiryMinutes = expiryMinutes;
    }

    public String issue(BankPrincipal p) {
        Instant now = Instant.now();
        var b = Jwts.builder()
                .subject(p.username())
                .claim("uid", p.userId())
                .claim("role", p.role())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiryMinutes, ChronoUnit.MINUTES)));
        if (p.customerId() != null) b.claim("cid", p.customerId());
        return b.signWith(key).compact();
    }

    public BankPrincipal parse(String token) {
        Claims c = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        Number cid = c.get("cid", Number.class);
        return new BankPrincipal(c.get("uid", Number.class).longValue(), c.getSubject(),
                c.get("role", String.class), cid == null ? null : cid.longValue());
    }
}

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
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class JwtService {
    private final SecretKey key;
    private final long expiryMinutes;
    // Signed-out tokens until they expire.
    // ponytail: in memory, so a restart forgets them (they work again until expiry); use a DB table for that or for several instances
    private final ConcurrentHashMap<String, Date> revoked = new ConcurrentHashMap<>();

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
                .id(UUID.randomUUID().toString())   // unique per sign-in, so signing out one session never ends another
                .subject(p.username())
                .claim("uid", p.userId())
                .claim("role", p.role())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(expiryMinutes, ChronoUnit.MINUTES)));
        if (p.customerId() != null) b.claim("cid", p.customerId());
        return b.signWith(key).compact();
    }

    public BankPrincipal parse(String token) {
        if (revoked.containsKey(token)) throw new IllegalStateException("signed out");
        Claims c = claims(token);
        Number cid = c.get("cid", Number.class);
        return new BankPrincipal(c.get("uid", Number.class).longValue(), c.getSubject(),
                c.get("role", String.class), cid == null ? null : cid.longValue());
    }

    /** Sign-out: the token stops working now instead of when it expires. Invalid or expired tokens are ignored. */
    public void revoke(String token) {
        try {
            revoked.put(token, claims(token).getExpiration());
        } catch (Exception ignored) {
            return;
        }
        Date now = new Date();
        revoked.values().removeIf(exp -> exp.before(now)); // expired tokens fail anyway
    }

    private Claims claims(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}

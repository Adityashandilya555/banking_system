package com.bank.security;

import com.bank.service.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts failed sign-ins (and sign-ups) per key, e.g. "user:asha" or "ip:10.0.0.7", in a 15-minute window.
 * At the limit, further attempts get 429 until the window ends, even with the right password.
 */
// ponytail: in-memory and per instance; move the counts to Redis or the database if the API runs on several instances.
// Behind a reverse proxy set server.forward-headers-strategy so getRemoteAddr() is the client, not the proxy.
@Component
public class LoginThrottle {
    public static final Duration WINDOW = Duration.ofMinutes(15);
    private record Window(int count, Instant start) {}
    private final ConcurrentHashMap<String, Window> counts = new ConcurrentHashMap<>();

    public void check(String key, int max) {
        Window w = counts.get(key);
        if (w == null || w.count() < max) return;
        Duration left = Duration.between(Instant.now(), w.start().plus(WINDOW));
        if (!left.isNegative())
            throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again in " + (left.toMinutes() + 1) + " minutes.");
    }

    public void record(String key) {
        Instant now = Instant.now();
        counts.compute(key, (k, w) -> w == null || w.start().plus(WINDOW).isBefore(now) ? new Window(1, now) : new Window(w.count() + 1, w.start()));
        if (counts.size() > 10_000) counts.values().removeIf(w -> w.start().plus(WINDOW).isBefore(now)); // bound memory under spraying
    }

    public void clear(String key) { counts.remove(key); }
}

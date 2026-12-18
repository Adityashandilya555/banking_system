package com.bank.security;

import com.bank.service.BusinessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts sign-in (and sign-up) attempts per key, e.g. "user:asha" or "ip:10.0.0.7", in a 15-minute window.
 * An attempt is counted when it starts, in one atomic step with the limit check, so parallel requests can't all
 * slip under the limit; a sign-in that turns out right gives its count back. At the limit, further attempts get 429
 * until the window ends, even with the right password.
 */
// ponytail: in-memory and per instance; move the counts to Redis or the database if the API runs on several instances.
// Behind a reverse proxy set server.forward-headers-strategy so getRemoteAddr() is the client, not the proxy.
@Component
public class LoginThrottle {
    public static final Duration WINDOW = Duration.ofMinutes(15);
    private record Window(int count, Instant start) {}
    private final ConcurrentHashMap<String, Window> counts = new ConcurrentHashMap<>();

    /** Counts one attempt, or throws 429 (counting nothing) when the key is at its limit. */
    public void acquire(String key, int max) {
        Instant now = Instant.now();
        counts.compute(key, (k, w) -> {   // a throw here leaves the entry unchanged
            if (w == null || w.start().plus(WINDOW).isBefore(now)) return new Window(1, now);
            if (w.count() >= max) {
                Duration left = Duration.between(now, w.start().plus(WINDOW));
                throw new BusinessException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Try again in " + (left.toMinutes() + 1) + " minutes.");
            }
            return new Window(w.count() + 1, w.start());
        });
        if (counts.size() > 10_000) counts.values().removeIf(w -> w.start().plus(WINDOW).isBefore(now)); // bound memory under spraying
    }

    /** Gives back an attempt that shouldn't count, e.g. a correct password. */
    public void release(String key) {
        counts.computeIfPresent(key, (k, w) -> w.count() <= 1 ? null : new Window(w.count() - 1, w.start()));
    }

    public void clear(String key) { counts.remove(key); }
}

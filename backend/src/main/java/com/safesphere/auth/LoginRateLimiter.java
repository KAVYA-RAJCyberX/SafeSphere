package com.safesphere.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks failed login attempts and blocks a key after N consecutive failures
 * for a configurable lockout window (default: 5 attempts, 15 minutes).
 */
@Service
public class LoginRateLimiter {

    private final int maxAttempts;
    private final Duration lockDuration;
    private final ConcurrentHashMap<String, AttemptState> attempts = new ConcurrentHashMap<>();

    public LoginRateLimiter(
            @Value("${safesphere.security.login-rate-limit.max-attempts:5}") int maxAttempts,
            @Value("${safesphere.security.login-rate-limit.lock-minutes:15}") long lockMinutes
    ) {
        this.maxAttempts = maxAttempts;
        this.lockDuration = Duration.ofMinutes(lockMinutes);
    }

    public boolean isBlocked(String key) {
        String normalized = normalize(key);
        AttemptState state = attempts.get(normalized);
        if (state == null || state.blockedUntil == null) {
            return false;
        }
        if (Instant.now().isBefore(state.blockedUntil)) {
            return true;
        }
        attempts.remove(normalized);
        return false;
    }

    public void recordFailure(String key) {
        String normalized = normalize(key);
        Instant now = Instant.now();
        attempts.compute(normalized, (k, existing) -> {
            if (existing == null || (existing.blockedUntil != null && !now.isBefore(existing.blockedUntil))) {
                int count = 1;
                return new AttemptState(count, count >= maxAttempts ? now.plus(lockDuration) : null);
            }
            int nextCount = existing.failedCount + 1;
            Instant blockedUntil = nextCount >= maxAttempts ? now.plus(lockDuration) : existing.blockedUntil;
            return new AttemptState(nextCount, blockedUntil);
        });
    }

    public void recordSuccess(String key) {
        attempts.remove(normalize(key));
    }

    public void resetAll() {
        attempts.clear();
    }

    private String normalize(String key) {
        return key == null ? "" : key.trim().toLowerCase(Locale.ROOT);
    }

    private record AttemptState(int failedCount, Instant blockedUntil) {
    }
}

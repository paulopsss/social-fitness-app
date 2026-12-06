package com.fitly.app.security;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Slows down password guessing: after MAX_FAILURES wrong passwords for one
 * account, that account cannot log in for LOCK_TIME. A correct login resets
 * the count. Kept in memory, so a restart clears it, which is fine for one server.
 */
@Component
public class LoginAttemptService {

    static final int MAX_FAILURES = 5;
    static final Duration LOCK_TIME = Duration.ofMinutes(15);
    private static final int CLEANUP_SIZE = 10_000;

    private record Attempts(int failures, Instant lastFailure) {
    }

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Clock clock;

    /** Used by Spring. */
    public LoginAttemptService() {
        this(Clock.systemUTC());
    }

    /** Lets tests move time forward. */
    LoginAttemptService(Clock clock) {
        this.clock = clock;
    }

    /** How long the account stays locked, or empty when it may try to log in. */
    public Optional<Duration> lockedFor(String key) {
        Attempts current = attempts.get(key);
        if (current == null || current.failures() < MAX_FAILURES) {
            return Optional.empty();
        }
        Duration left = Duration.between(clock.instant(), current.lastFailure().plus(LOCK_TIME));
        if (left.isNegative() || left.isZero()) {
            attempts.remove(key);
            return Optional.empty();
        }
        return Optional.of(left);
    }

    /** Counts one wrong password. */
    public void recordFailure(String key) {
        if (attempts.size() > CLEANUP_SIZE) {
            Instant cutoff = clock.instant().minus(LOCK_TIME);
            attempts.values().removeIf(a -> a.lastFailure().isBefore(cutoff));
        }
        attempts.merge(key, new Attempts(1, clock.instant()),
                (old, one) -> new Attempts(old.failures() + 1, one.lastFailure()));
    }

    /** Forgets the failures after a correct login. */
    public void recordSuccess(String key) {
        attempts.remove(key);
    }
}

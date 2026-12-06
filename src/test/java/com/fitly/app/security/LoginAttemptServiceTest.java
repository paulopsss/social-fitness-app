package com.fitly.app.security;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginAttemptServiceTest {

    /** A clock the test can move forward. */
    private static final class MovableClock extends Clock {
        private Instant now = Instant.parse("2026-12-01T10:00:00Z");

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    private final MovableClock clock = new MovableClock();
    private final LoginAttemptService service = new LoginAttemptService(clock);

    @Test
    void fewerThanFiveFailuresDoNotLock() {
        for (int i = 0; i < LoginAttemptService.MAX_FAILURES - 1; i++) {
            service.recordFailure("a@x.com");
        }
        assertTrue(service.lockedFor("a@x.com").isEmpty());
    }

    @Test
    void fiveFailuresLockOnlyThatAccountUntilTheTimeIsUp() {
        for (int i = 0; i < LoginAttemptService.MAX_FAILURES; i++) {
            service.recordFailure("a@x.com");
        }
        assertTrue(service.lockedFor("a@x.com").isPresent());
        assertTrue(service.lockedFor("b@x.com").isEmpty());

        clock.now = clock.now.plus(LoginAttemptService.LOCK_TIME).plus(Duration.ofSeconds(1));
        assertFalse(service.lockedFor("a@x.com").isPresent());
    }

    @Test
    void aCorrectLoginResetsTheCount() {
        for (int i = 0; i < LoginAttemptService.MAX_FAILURES - 1; i++) {
            service.recordFailure("a@x.com");
        }
        service.recordSuccess("a@x.com");
        service.recordFailure("a@x.com");
        assertTrue(service.lockedFor("a@x.com").isEmpty());
    }
}

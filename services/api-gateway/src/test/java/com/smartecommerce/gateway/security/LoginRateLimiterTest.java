package com.smartecommerce.gateway.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginRateLimiterTest {
    @Test
    void allowsConfiguredAttemptsAndResetsAfterTheWindow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        LoginRateLimiter limiter =
                new InMemoryLoginRateLimiter(2, Duration.ofSeconds(30), clock);

        assertTrue(limiter.tryAcquire("192.0.2.1").block().allowed());
        assertTrue(limiter.tryAcquire("192.0.2.1").block().allowed());
        var rejected = limiter.tryAcquire("192.0.2.1").block();
        assertFalse(rejected.allowed());
        assertEquals(30, rejected.retryAfterSeconds());

        clock.advance(Duration.ofSeconds(30));
        assertTrue(limiter.tryAcquire("192.0.2.1").block().allowed());
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }

        private void advance(Duration duration) {
            now = now.plus(duration);
        }
    }
}

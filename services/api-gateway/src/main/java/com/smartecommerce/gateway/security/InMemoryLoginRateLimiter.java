package com.smartecommerce.gateway.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import reactor.core.publisher.Mono;

public class InMemoryLoginRateLimiter implements LoginRateLimiter {
    private static final int MAX_TRACKED_CLIENTS = 10_000;
    private static final Duration CLEANUP_INTERVAL = Duration.ofSeconds(60);

    private final Map<String, Window> windows = new LinkedHashMap<>(16, 0.75f, true);
    private final int maxAttempts;
    private final Duration windowDuration;
    private final Clock clock;
    private Instant nextCleanup = Instant.MIN;

    public InMemoryLoginRateLimiter(int maxAttempts, Duration windowDuration, Clock clock) {
        if (maxAttempts < 1 || windowDuration == null || windowDuration.isZero()
                || windowDuration.isNegative() || clock == null) {
            throw new IllegalArgumentException("Invalid login rate-limit configuration");
        }
        this.maxAttempts = maxAttempts;
        this.windowDuration = windowDuration;
        this.clock = clock;
    }

    @Override
    public Mono<Decision> tryAcquire(String clientKey) {
        return Mono.fromSupplier(() -> acquire(clientKey));
    }

    private synchronized Decision acquire(String clientKey) {
        Instant now = clock.instant();
        cleanupExpired(now);
        String key = normalize(clientKey);
        Window current = windows.get(key);
        if (current == null) {
            if (windows.size() >= MAX_TRACKED_CLIENTS) {
                return new Decision(false, roundedWindowSeconds());
            }
            windows.put(key, new Window(now, 1));
            return new Decision(true, 0);
        }
        Instant expiresAt = current.startedAt().plus(windowDuration);
        if (!now.isBefore(expiresAt)) {
            windows.put(key, new Window(now, 1));
            return new Decision(true, 0);
        }
        if (current.attempts() >= maxAttempts) {
            return new Decision(false, retryAfterSeconds(now, expiresAt));
        }
        windows.put(key, new Window(current.startedAt(), current.attempts() + 1));
        return new Decision(true, 0);
    }

    private void cleanupExpired(Instant now) {
        if (now.isBefore(nextCleanup)) return;
        Iterator<Map.Entry<String, Window>> entries = windows.entrySet().iterator();
        while (entries.hasNext()) {
            Window entry = entries.next().getValue();
            if (!now.isBefore(entry.startedAt().plus(windowDuration))) entries.remove();
        }
        nextCleanup = now.plus(CLEANUP_INTERVAL);
    }

    private long roundedWindowSeconds() {
        long millis = windowDuration.toMillis();
        return Math.max(1, millis / 1000 + (millis % 1000 == 0 ? 0 : 1));
    }

    private static long retryAfterSeconds(Instant now, Instant expiresAt) {
        long millis = Math.max(0, Duration.between(now, expiresAt).toMillis());
        return Math.max(1, millis / 1000 + (millis % 1000 == 0 ? 0 : 1));
    }

    private static String normalize(String clientKey) {
        return clientKey == null || clientKey.isBlank() ? "unknown" : clientKey;
    }

    private record Window(Instant startedAt, int attempts) {}
}

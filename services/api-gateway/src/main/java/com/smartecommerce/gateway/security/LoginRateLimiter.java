package com.smartecommerce.gateway.security;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class LoginRateLimiter {
    private static final int MAX_TRACKED_CLIENTS = 10_000;
    private static final Duration CLEANUP_INTERVAL = Duration.ofSeconds(60);

    private final Map<String, Window> windows = new LinkedHashMap<>(16, 0.75f, true);
    private final int maxAttempts;
    private final Duration windowDuration;
    private final Clock clock;
    private Instant nextCleanup = Instant.MIN;

    @Autowired
    public LoginRateLimiter(
            @Value("${gateway.login-rate-limit.max-attempts:10}") int maxAttempts,
            @Value("${gateway.login-rate-limit.window-seconds:60}") long windowSeconds) {
        this(maxAttempts, Duration.ofSeconds(windowSeconds), Clock.systemUTC());
    }

    LoginRateLimiter(int maxAttempts, Duration windowDuration, Clock clock) {
        if (maxAttempts < 1 || windowDuration == null || windowDuration.isZero()
                || windowDuration.isNegative() || clock == null) {
            throw new IllegalArgumentException("Invalid login rate-limit configuration");
        }
        this.maxAttempts = maxAttempts;
        this.windowDuration = windowDuration;
        this.clock = clock;
    }

    public synchronized boolean tryAcquire(String clientKey) {
        Instant now = clock.instant();
        cleanupExpired(now);
        String key = normalize(clientKey);
        Window current = windows.get(key);
        if (current == null) {
            if (windows.size() >= MAX_TRACKED_CLIENTS) return false;
            windows.put(key, new Window(now, 1));
            return true;
        }
        if (!now.isBefore(current.startedAt().plus(windowDuration))) {
            windows.put(key, new Window(now, 1));
            return true;
        }
        if (current.attempts() >= maxAttempts) return false;
        windows.put(key, new Window(current.startedAt(), current.attempts() + 1));
        return true;
    }

    public synchronized long retryAfterSeconds(String clientKey) {
        Window current = windows.get(normalize(clientKey));
        if (current == null) return roundedWindowSeconds();
        long remainingMillis = Duration.between(
                clock.instant(), current.startedAt().plus(windowDuration)).toMillis();
        return Math.max(1, (remainingMillis + 999) / 1000);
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
        return Math.max(1, (windowDuration.toMillis() + 999) / 1000);
    }

    private static String normalize(String clientKey) {
        return clientKey == null || clientKey.isBlank() ? "unknown" : clientKey;
    }

    private record Window(Instant startedAt, int attempts) {}
}

package com.smartecommerce.gateway.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import reactor.core.publisher.Mono;

public class RedisLoginRateLimiter implements LoginRateLimiter {
    private static final String KEY_PREFIX = "gateway:login-rate-limit:";
    private static final RedisScript<Long> INCREMENT_SCRIPT = new DefaultRedisScript<>("""
            local attempts = redis.call('INCR', KEYS[1])
            if attempts == 1 then
              redis.call('PEXPIRE', KEYS[1], ARGV[1])
            end
            return attempts
            """, Long.class);

    private final ReactiveStringRedisTemplate redis;
    private final int maxAttempts;
    private final Duration windowDuration;

    public RedisLoginRateLimiter(
            ReactiveStringRedisTemplate redis, int maxAttempts, Duration windowDuration) {
        if (redis == null || maxAttempts < 1 || windowDuration == null
                || windowDuration.isZero() || windowDuration.isNegative()) {
            throw new IllegalArgumentException("Invalid shared login rate-limit configuration");
        }
        this.redis = redis;
        this.maxAttempts = maxAttempts;
        this.windowDuration = windowDuration;
    }

    @Override
    public Mono<Decision> tryAcquire(String clientKey) {
        String key = keyFor(clientKey);
        return redis.execute(
                        INCREMENT_SCRIPT,
                        List.of(key),
                        Long.toString(windowDuration.toMillis()))
                .next()
                .switchIfEmpty(Mono.error(new LoginRateLimitStoreUnavailableException(
                        new IllegalStateException("Shared rate-limit store returned no result"))))
                .flatMap(attempts -> {
                    if (attempts < 1) {
                        return Mono.error(new LoginRateLimitStoreUnavailableException(
                                new IllegalStateException("Shared rate-limit store returned an invalid counter")));
                    }
                    return attempts <= maxAttempts
                            ? Mono.just(new Decision(true, 0))
                            : retryAfter(key);
                })
                .onErrorMap(DataAccessException.class, LoginRateLimitStoreUnavailableException::new);
    }

    private Mono<Decision> retryAfter(String key) {
        return redis.getExpire(key)
                .switchIfEmpty(Mono.error(new LoginRateLimitStoreUnavailableException(
                        new IllegalStateException("Shared rate-limit store returned no TTL"))))
                .flatMap(remaining -> {
                    long remainingMillis = remaining.toMillis();
                    if (remainingMillis == -1) {
                        return Mono.error(new LoginRateLimitStoreUnavailableException(
                                new IllegalStateException("Rate-limit key has no expiry")));
                    }
                    if (remainingMillis == -2) {
                        return Mono.just(new Decision(true, 0));
                    }
                    long retryAfterSeconds = Math.max(
                            1,
                            remainingMillis / 1000 + (remainingMillis % 1000 == 0 ? 0 : 1));
                    return Mono.just(new Decision(false, retryAfterSeconds));
                })
                .onErrorMap(DataAccessException.class, LoginRateLimitStoreUnavailableException::new);
    }

    private static String keyFor(String clientKey) {
        String normalized = clientKey == null || clientKey.isBlank() ? "unknown" : clientKey;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(normalized.getBytes(StandardCharsets.UTF_8));
            return KEY_PREFIX + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}

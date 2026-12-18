package com.smartecommerce.gateway.security;

import java.time.Clock;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;

@Configuration(proxyBeanMethods = false)
public class LoginRateLimitConfiguration {
    @Bean
    @ConditionalOnProperty(
            name = "gateway.login-rate-limit.store",
            havingValue = "memory",
            matchIfMissing = true)
    LoginRateLimiter inMemoryLoginRateLimiter(
            @Value("${gateway.login-rate-limit.max-attempts:10}") int maxAttempts,
            @Value("${gateway.login-rate-limit.window-seconds:60}") long windowSeconds) {
        return new InMemoryLoginRateLimiter(
                maxAttempts, Duration.ofSeconds(windowSeconds), Clock.systemUTC());
    }

    @Bean
    @ConditionalOnProperty(name = "gateway.login-rate-limit.store", havingValue = "redis")
    LoginRateLimiter redisLoginRateLimiter(
            ReactiveStringRedisTemplate redis,
            @Value("${gateway.login-rate-limit.max-attempts:10}") int maxAttempts,
            @Value("${gateway.login-rate-limit.window-seconds:60}") long windowSeconds) {
        return new RedisLoginRateLimiter(redis, maxAttempts, Duration.ofSeconds(windowSeconds));
    }
}

package com.smartecommerce.gateway.security;

import reactor.core.publisher.Mono;

public interface LoginRateLimiter {
    Mono<Decision> tryAcquire(String clientKey);

    record Decision(boolean allowed, long retryAfterSeconds) {}
}

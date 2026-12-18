package com.smartecommerce.gateway.security;

public class LoginRateLimitStoreUnavailableException extends RuntimeException {
    public LoginRateLimitStoreUnavailableException(Throwable cause) {
        super("Shared login rate-limit store is unavailable", cause);
    }
}

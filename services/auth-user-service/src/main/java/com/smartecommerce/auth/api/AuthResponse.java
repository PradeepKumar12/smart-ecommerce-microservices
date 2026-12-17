package com.smartecommerce.auth.api;

public record AuthResponse(String token, UserResponse user) {
}

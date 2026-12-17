package com.smartecommerce.auth.api;

public record UserResponse(
        String id,
        String email,
        String role,
        String storeName
) {
}

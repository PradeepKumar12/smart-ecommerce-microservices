package com.smartecommerce.gateway.config;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CorsConfigTest {
    private final CorsConfig config = new CorsConfig();

    @Test
    void rejectsWildcardOriginsWhenCredentialsAreEnabled() {
        assertThrows(IllegalStateException.class, () -> config.corsWebFilter("*"));
        assertThrows(IllegalStateException.class,
                () -> config.corsWebFilter("https://shop.example,https://*.example"));
    }

    @Test
    void acceptsExplicitOrigins() {
        assertDoesNotThrow(() -> config.corsWebFilter("https://shop.example,http://localhost:5173"));
    }
}

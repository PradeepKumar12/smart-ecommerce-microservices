package com.smartecommerce.gateway.filter;

import com.smartecommerce.gateway.security.JwtValidator;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class SecurityAndCorrelationFilterTest {

    private final SecurityAndCorrelationFilter filter =
            new SecurityAndCorrelationFilter(
                    new JwtValidator("phase-three-gateway-secret-key-32-bytes-minimum"),
                    JsonMapper.builder().build()
            );

    @Test
    void rejectsWrongRoleForSellerRoute() {
        assertEquals("ROLE_SELLER",
                filter.requiredRole("/api/seller/products", HttpMethod.GET));
    }

    @Test
    void publicAuthAndGetProductRoutesDoNotRequireToken() {
        assertEquals(true,
                filter.isPublic("/api/auth/register", HttpMethod.POST));
        assertEquals(true,
                filter.isPublic("/api/auth/login", HttpMethod.POST));
        assertEquals(true,
                filter.isPublic("/api/products/100", HttpMethod.GET));
        assertEquals(false,
                filter.isPublic("/api/products/100", HttpMethod.DELETE));
    }

    @Test
    void stripsSpoofedTrustedHeadersBeforeForwarding() {
        MockServerHttpRequest request = MockServerHttpRequest
                .post("/api/auth/register")
                .header("X-User-Id", "attacker")
                .header("X-User-Role", "ROLE_ADMIN")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        final ServerWebExchange[] forwarded = new ServerWebExchange[1];

        Mono<Void> result = filter.filter(exchange, chainExchange -> {
            forwarded[0] = chainExchange;
            return Mono.empty();
        });

        result.block();
        assertNotNull(forwarded[0].getRequest());
        assertNull(forwarded[0].getRequest().getHeaders().getFirst("X-User-Id"));
        assertNull(forwarded[0].getRequest().getHeaders().getFirst("X-User-Role"));
        assertNotNull(forwarded[0].getRequest().getHeaders().getFirst("X-Correlation-Id"));
    }
}

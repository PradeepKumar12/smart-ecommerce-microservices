package com.smartecommerce.gateway.filter;

import com.smartecommerce.gateway.security.JwtValidator;
import com.smartecommerce.gateway.security.AccountStatusClient;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import io.jsonwebtoken.Claims;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

class SecurityAndCorrelationFilterTest {

    private final SecurityAndCorrelationFilter filter =
            new SecurityAndCorrelationFilter(
                    new JwtValidator("phase-three-gateway-secret-key-32-bytes-minimum"),
                    JsonMapper.builder().build(),
                    org.mockito.Mockito.mock(AccountStatusClient.class)
            );

    @Test
    void rejectsWrongRoleForSellerRoute() {
        assertEquals("ROLE_SELLER",
                filter.requiredRole("/api/seller/products", HttpMethod.GET));
        assertEquals("ROLE_SELLER",
                filter.requiredRole("/api/seller/orders", HttpMethod.GET));
    }

    @Test
    void publicAuthAndGetProductRoutesDoNotRequireToken() {
        assertEquals(true,
                filter.isPublic("/api/auth/register", HttpMethod.POST));
        assertEquals(true,
                filter.isPublic("/api/auth/login", HttpMethod.POST));
        assertEquals(true,
                filter.isPublic("/api/products/100", HttpMethod.GET));
        assertEquals(true,
                filter.isPublic("/api/products", HttpMethod.GET));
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

    @Test
    void adminRouteRequiresAuthenticationAndRoleAndChecksAccountState() {
        JwtValidator validator = mock(JwtValidator.class);
        AccountStatusClient accounts = mock(AccountStatusClient.class);
        Claims claims = mock(Claims.class);
        when(validator.validate("token")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("user");
        var tested = new SecurityAndCorrelationFilter(validator, JsonMapper.builder().build(), accounts);
        var anonymous = MockServerWebExchange.from(MockServerHttpRequest.get("/api/admin/sales").build());
        tested.filter(anonymous, exchange -> Mono.empty()).block();
        assertEquals(HttpStatus.UNAUTHORIZED, anonymous.getResponse().getStatusCode());
        for (String role : new String[] {"ROLE_CUSTOMER", "ROLE_SELLER"}) {
            when(claims.get("role", String.class)).thenReturn(role);
            var forbidden = MockServerWebExchange.from(MockServerHttpRequest.get("/api/admin/sales")
                    .header("Authorization", "Bearer token").build());
            tested.filter(forbidden, exchange -> Mono.empty()).block();
            assertEquals(HttpStatus.FORBIDDEN, forbidden.getResponse().getStatusCode());
        }
        when(claims.get("role", String.class)).thenReturn("ROLE_ADMIN");
        when(accounts.active("Bearer token")).thenReturn(Mono.just(false))
                .thenReturn(Mono.just(true))
                .thenReturn(Mono.error(new WebClientResponseException(500, "unavailable", null, null, null)));
        var disabled = MockServerWebExchange.from(MockServerHttpRequest.get("/api/admin/sales")
                .header("Authorization", "Bearer token").build());
        tested.filter(disabled, exchange -> Mono.empty()).block();
        assertEquals(HttpStatus.UNAUTHORIZED, disabled.getResponse().getStatusCode());
        AtomicBoolean forwarded = new AtomicBoolean();
        var active = MockServerWebExchange.from(MockServerHttpRequest.get("/api/admin/sales")
                .header("Authorization", "Bearer token").build());
        tested.filter(active, exchange -> { forwarded.set(true); return Mono.empty(); }).block();
        assertEquals(true, forwarded.get());
        var unavailable = MockServerWebExchange.from(MockServerHttpRequest.get("/api/admin/sales")
                .header("Authorization", "Bearer token").build());
        tested.filter(unavailable, exchange -> Mono.empty()).block();
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, unavailable.getResponse().getStatusCode());
    }
}

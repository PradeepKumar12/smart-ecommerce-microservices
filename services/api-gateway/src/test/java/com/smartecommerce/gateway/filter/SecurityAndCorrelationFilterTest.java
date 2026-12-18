package com.smartecommerce.gateway.filter;

import com.smartecommerce.gateway.security.JwtValidator;
import com.smartecommerce.gateway.security.AccountStatusClient;
import com.smartecommerce.gateway.security.InMemoryLoginRateLimiter;
import com.smartecommerce.gateway.security.LoginRateLimiter;
import com.smartecommerce.gateway.security.LoginRateLimitStoreUnavailableException;
import java.time.Clock;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import io.jsonwebtoken.Claims;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.net.InetSocketAddress;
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
                    org.mockito.Mockito.mock(AccountStatusClient.class),
                    rateLimiter(10, 60)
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
    void replacesMalformedCorrelationIdAndReturnsCanonicalId() {
        MockServerHttpRequest request = MockServerHttpRequest
                .post("/api/auth/register")
                .header("X-Correlation-Id", "not-a-uuid")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        final ServerWebExchange[] forwarded = new ServerWebExchange[1];

        filter.filter(exchange, chainExchange -> {
            forwarded[0] = chainExchange;
            return Mono.empty();
        }).block();

        String correlationId = forwarded[0].getRequest().getHeaders().getFirst("X-Correlation-Id");
        assertNotNull(correlationId);
        assertEquals(correlationId, exchange.getResponse().getHeaders().getFirst("X-Correlation-Id"));
        assertEquals(correlationId, UUID.fromString(correlationId).toString());
    }

    @Test
    void exposesOpenApiUiAndDocumentRoutesWithoutAuthentication() {
        assertEquals(true, filter.isPublic("/v3/api-docs", HttpMethod.GET));
        assertEquals(true, filter.isPublic("/swagger-ui/index.html", HttpMethod.GET));
    }

    @Test
    void adminRouteRequiresAuthenticationAndRoleAndChecksAccountState() {
        JwtValidator validator = mock(JwtValidator.class);
        AccountStatusClient accounts = mock(AccountStatusClient.class);
        Claims claims = mock(Claims.class);
        when(validator.validate("token")).thenReturn(claims);
        when(claims.getSubject()).thenReturn("user");
        var tested = new SecurityAndCorrelationFilter(validator, JsonMapper.builder().build(), accounts,
                rateLimiter(10, 60));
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

    @Test
    void rateLimitsLoginByRemoteAddressAndAddsSecurityHeaders() {
        var tested = new SecurityAndCorrelationFilter(
                new JwtValidator("phase-three-gateway-secret-key-32-bytes-minimum"),
                JsonMapper.builder().build(), mock(AccountStatusClient.class), rateLimiter(1, 60));
        var request = MockServerHttpRequest.post("/api/auth/login")
                .remoteAddress(new InetSocketAddress("127.0.0.1", 12345)).build();
        var first = MockServerWebExchange.from(request);
        tested.filter(first, exchange -> Mono.empty()).block();
        assertEquals("nosniff", first.getResponse().getHeaders().getFirst("X-Content-Type-Options"));
        assertEquals("DENY", first.getResponse().getHeaders().getFirst("X-Frame-Options"));

        var second = MockServerWebExchange.from(request);
        tested.filter(second, exchange -> Mono.empty()).block();

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, second.getResponse().getStatusCode());
        assertNotNull(second.getResponse().getHeaders().getFirst("Retry-After"));
    }

    @Test
    void usesAppendedClientAddressFromPrivateProxyForwardingHeader() {
        var tested = new SecurityAndCorrelationFilter(
                new JwtValidator("phase-three-gateway-secret-key-32-bytes-minimum"),
                JsonMapper.builder().build(), mock(AccountStatusClient.class), rateLimiter(1, 60));
        var proxyAddress = new InetSocketAddress("172.20.0.5", 8080);
        var first = MockServerWebExchange.from(MockServerHttpRequest.post("/api/auth/login")
                .remoteAddress(proxyAddress)
                .header("X-Forwarded-For", "192.0.2.99, 198.51.100.10").build());
        var secondClient = MockServerWebExchange.from(MockServerHttpRequest.post("/api/auth/login")
                .remoteAddress(proxyAddress)
                .header("X-Forwarded-For", "203.0.113.55, 198.51.100.11").build());
        var sameClientWithSpoofedPrefix = MockServerWebExchange.from(MockServerHttpRequest.post("/api/auth/login")
                .remoteAddress(proxyAddress)
                .header("X-Forwarded-For", "203.0.113.56, 198.51.100.10").build());

        tested.filter(first, exchange -> Mono.empty()).block();
        tested.filter(secondClient, exchange -> Mono.empty()).block();
        tested.filter(sameClientWithSpoofedPrefix, exchange -> Mono.empty()).block();

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, sameClientWithSpoofedPrefix.getResponse().getStatusCode());
    }

    @Test
    void failsClosedWhenSharedRateLimitStoreIsUnavailable() {
        LoginRateLimiter limiter = mock(LoginRateLimiter.class);
        when(limiter.tryAcquire("127.0.0.1")).thenReturn(Mono.error(
                new LoginRateLimitStoreUnavailableException(
                        new IllegalStateException("store unavailable"))));
        var tested = new SecurityAndCorrelationFilter(
                new JwtValidator("phase-three-gateway-secret-key-32-bytes-minimum"),
                JsonMapper.builder().build(), mock(AccountStatusClient.class), limiter);
        var exchange = MockServerWebExchange.from(MockServerHttpRequest.post("/api/auth/login")
                .remoteAddress(new InetSocketAddress("127.0.0.1", 12345)).build());

        tested.filter(exchange, ignored -> Mono.empty()).block();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exchange.getResponse().getStatusCode());
    }

    private static LoginRateLimiter rateLimiter(int maxAttempts, long windowSeconds) {
        return new InMemoryLoginRateLimiter(
                maxAttempts, Duration.ofSeconds(windowSeconds), Clock.systemUTC());
    }
}

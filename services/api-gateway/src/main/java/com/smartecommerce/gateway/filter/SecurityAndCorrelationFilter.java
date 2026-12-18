package com.smartecommerce.gateway.filter;

import com.smartecommerce.contracts.CommonErrorResponse;
import com.smartecommerce.gateway.security.JwtValidator;
import com.smartecommerce.gateway.security.AccountStatusClient;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import org.springframework.web.reactive.function.client.WebClientException;
import java.util.concurrent.TimeoutException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Component
public class SecurityAndCorrelationFilter implements GlobalFilter, Ordered {

    private final JwtValidator jwtValidator;
    private final JsonMapper jsonMapper;
    private final AccountStatusClient accountStatus;

    public SecurityAndCorrelationFilter(JwtValidator jwtValidator,
                                        JsonMapper jsonMapper,
                                        AccountStatusClient accountStatus) {
        this.jwtValidator = jwtValidator;
        this.jsonMapper = jsonMapper;
        this.accountStatus = accountStatus;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        HttpMethod method = exchange.getRequest().getMethod();

        String correlationId = exchange.getRequest()
                .getHeaders()
                .getFirst("X-Correlation-Id");
        if (correlationId == null || correlationId.isBlank()) {
            correlationId = UUID.randomUUID().toString();
        }
        final String finalCorrelationId = correlationId;

        ServerHttpRequest.Builder builder = exchange.getRequest()
                .mutate()
                .headers(headers -> {
                    headers.remove("X-User-Id");
                    headers.remove("X-User-Role");
                    headers.remove("X-User-Roles");
                    headers.set("X-Correlation-Id", finalCorrelationId);
                });

        if (isPublic(path, method)) {
            return chain.filter(exchange.mutate().request(builder.build()).build());
        }

        String authorization = exchange.getRequest()
                .getHeaders()
                .getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return unauthorized(exchange, finalCorrelationId, "Authentication required");
        }

        try {
            Claims claims = jwtValidator.validate(authorization.substring(7));
            String userId = claims.getSubject();
            String role = claims.get("role", String.class);
            if (userId == null || userId.isBlank() || role == null || role.isBlank()) {
                return unauthorized(exchange, finalCorrelationId, "Authentication required");
            }

            String requiredRole = requiredRole(path, method);
            if (requiredRole != null && !requiredRole.equals(role)) {
                return forbidden(exchange, finalCorrelationId,
                        "Insufficient permissions");
            }

            builder.headers(headers -> {
                headers.set("X-User-Id", userId);
                headers.set("X-User-Role", role);
                headers.set("X-User-Roles", role);
            });
            return accountStatus.active(authorization)
                    .onErrorMap(WebClientException.class, AccountCheckFailure::new)
                    .onErrorMap(TimeoutException.class, AccountCheckFailure::new)
                    .flatMap(active -> active
                            ? chain.filter(exchange.mutate().request(builder.build()).build())
                            : unauthorized(exchange, finalCorrelationId, "Authentication required"))
                    .onErrorResume(AccountCheckFailure.class, error ->
                            error(exchange, finalCorrelationId, HttpStatus.SERVICE_UNAVAILABLE,
                                    "Service Unavailable", "Account validation unavailable"));
        } catch (JwtException | IllegalArgumentException exception) {
            return unauthorized(exchange, finalCorrelationId, "Authentication required");
        }
    }

    boolean isPublic(String path, HttpMethod method) {
        if (path.startsWith("/actuator/health")) {
            return true;
        }
        if (path.equals("/api/auth/register")
                || path.equals("/api/auth/register/seller")
                || path.equals("/api/auth/login")) {
            return true;
        }
        return HttpMethod.GET.equals(method)
                && (path.equals("/api/products") || path.startsWith("/api/products/"));
    }

    String requiredRole(String path, HttpMethod method) {
        if (path.startsWith("/api/admin/")) {
            return "ROLE_ADMIN";
        }
        if (path.startsWith("/api/seller/")
                || (path.startsWith("/api/products/")
                && !HttpMethod.GET.equals(method))) {
            return "ROLE_SELLER";
        }
        return null;
    }

    private Mono<Void> unauthorized(ServerWebExchange exchange,
                                    String correlationId,
                                    String message) {
        return error(exchange, correlationId, HttpStatus.UNAUTHORIZED,
                "Unauthorized", message);
    }

    private Mono<Void> forbidden(ServerWebExchange exchange,
                                 String correlationId,
                                 String message) {
        return error(exchange, correlationId, HttpStatus.FORBIDDEN,
                "Forbidden", message);
    }

    private Mono<Void> error(ServerWebExchange exchange,
                             String correlationId,
                             HttpStatus status,
                             String error,
                             String message) {
        CommonErrorResponse body = new CommonErrorResponse(
                Instant.now(),
                status.value(),
                error,
                message,
                exchange.getRequest().getURI().getPath(),
                correlationId
        );
        String json = jsonMapper.writeValueAsString(body);
        exchange.getResponse().setStatusCode(status);
        exchange.getResponse().getHeaders()
                .setContentType(MediaType.APPLICATION_JSON);
        exchange.getResponse().getHeaders()
                .set("X-Correlation-Id", correlationId);
        DataBuffer buffer = exchange.getResponse()
                .bufferFactory()
                .wrap(json.getBytes(StandardCharsets.UTF_8));
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -100;
    }

    private static class AccountCheckFailure extends RuntimeException {
        AccountCheckFailure(Throwable cause) {
            super(cause);
        }
    }
}

package com.smartecommerce.gateway.filter;

import com.smartecommerce.contracts.CommonErrorResponse;
import com.smartecommerce.gateway.security.JwtValidator;
import com.smartecommerce.gateway.security.AccountStatusClient;
import com.smartecommerce.gateway.security.LoginRateLimiter;
import com.smartecommerce.gateway.security.LoginRateLimitStoreUnavailableException;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.concurrent.TimeoutException;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

@Component
public class SecurityAndCorrelationFilter implements GlobalFilter, Ordered {
    private static final Logger log = LoggerFactory.getLogger(SecurityAndCorrelationFilter.class);

    private final JwtValidator jwtValidator;
    private final JsonMapper jsonMapper;
    private final AccountStatusClient accountStatus;
    private final LoginRateLimiter loginRateLimiter;

    public SecurityAndCorrelationFilter(JwtValidator jwtValidator,
                                        JsonMapper jsonMapper,
                                        AccountStatusClient accountStatus,
                                        LoginRateLimiter loginRateLimiter) {
        this.jwtValidator = jwtValidator;
        this.jsonMapper = jsonMapper;
        this.accountStatus = accountStatus;
        this.loginRateLimiter = loginRateLimiter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        setSecurityHeaders(exchange);
        String path = exchange.getRequest().getURI().getPath();
        HttpMethod method = exchange.getRequest().getMethod();

        String correlationId = canonicalCorrelationId(exchange.getRequest()
                .getHeaders().getFirst("X-Correlation-Id"));
        final String finalCorrelationId = correlationId;
        exchange.getResponse().getHeaders().set("X-Correlation-Id", finalCorrelationId);

        if ("/api/auth/login".equals(path) && HttpMethod.POST.equals(method)) {
            String clientKey = clientAddress(exchange);
            return loginRateLimiter.tryAcquire(clientKey)
                    .flatMap(decision -> {
                        if (!decision.allowed()) {
                            exchange.getResponse().getHeaders().set(
                                    HttpHeaders.RETRY_AFTER,
                                    Long.toString(decision.retryAfterSeconds()));
                            return error(exchange, finalCorrelationId, HttpStatus.TOO_MANY_REQUESTS,
                                    "Too Many Requests", "Login rate limit exceeded");
                        }
                        return continueRequest(exchange, chain, path, method, finalCorrelationId);
                    })
                    .onErrorResume(LoginRateLimitStoreUnavailableException.class, failure -> {
                        log.atError()
                                .addKeyValue("correlationId", finalCorrelationId)
                                .addKeyValue("path", path)
                                .log("Shared login rate-limit store unavailable");
                        return error(exchange, finalCorrelationId, HttpStatus.SERVICE_UNAVAILABLE,
                                "Service Unavailable", "Login protection unavailable");
                    });
        }

        return continueRequest(exchange, chain, path, method, finalCorrelationId);
    }

    private Mono<Void> continueRequest(ServerWebExchange exchange,
                                       GatewayFilterChain chain,
                                       String path,
                                       HttpMethod method,
                                       String correlationId) {
        ServerHttpRequest.Builder builder = exchange.getRequest()
                .mutate()
                .headers(headers -> {
                    headers.remove("X-User-Id");
                    headers.remove("X-User-Role");
                    headers.remove("X-User-Roles");
                    headers.set("X-Correlation-Id", correlationId);
                });

        if (isPublic(path, method)) {
            return chain.filter(exchange.mutate().request(builder.build()).build());
        }

        String authorization = exchange.getRequest()
                .getHeaders()
                .getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            return unauthorized(exchange, correlationId, "Authentication required");
        }

        try {
            Claims claims = jwtValidator.validate(authorization.substring(7));
            String userId = claims.getSubject();
            String role = claims.get("role", String.class);
            if (userId == null || userId.isBlank() || role == null || role.isBlank()) {
                return unauthorized(exchange, correlationId, "Authentication required");
            }

            String requiredRole = requiredRole(path, method);
            if (requiredRole != null && !requiredRole.equals(role)) {
                return forbidden(exchange, correlationId,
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
                            : unauthorized(exchange, correlationId, "Authentication required"))
                    .onErrorResume(AccountCheckFailure.class, error ->
                            error(exchange, correlationId, HttpStatus.SERVICE_UNAVAILABLE,
                                    "Service Unavailable", "Account validation unavailable"));
        } catch (JwtException | IllegalArgumentException exception) {
            return unauthorized(exchange, correlationId, "Authentication required");
        }
    }

    boolean isPublic(String path, HttpMethod method) {
        if (path.startsWith("/actuator/health")) {
            return true;
        }
        if (path.startsWith("/v3/api-docs/") || path.startsWith("/swagger-ui/")
                || path.equals("/v3/api-docs") || path.equals("/swagger-ui.html")) {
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
        log.atWarn()
                .addKeyValue("correlationId", correlationId)
                .addKeyValue("status", status.value())
                .addKeyValue("path", exchange.getRequest().getURI().getPath())
                .log("Gateway request rejected");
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

    private static String canonicalCorrelationId(String value) {
        if (value != null && value.length() == 36) {
            try {
                String canonical = UUID.fromString(value).toString();
                if (canonical.equalsIgnoreCase(value)) {
                    return canonical;
                }
            } catch (IllegalArgumentException ignored) {
                // Replace malformed IDs before they are forwarded or logged.
            }
        }
        return UUID.randomUUID().toString();
    }

    private static void setSecurityHeaders(ServerWebExchange exchange) {
        Runnable applyHeaders = () -> {
            HttpHeaders headers = exchange.getResponse().getHeaders();
            headers.set("X-Content-Type-Options", "nosniff");
            headers.set("X-Frame-Options", "DENY");
            headers.set("Referrer-Policy", "strict-origin-when-cross-origin");
            headers.set("Permissions-Policy", "camera=(), microphone=(), geolocation=()");
            headers.set("Content-Security-Policy",
                    "default-src 'none'; frame-ancestors 'none'; base-uri 'none'");
        };
        applyHeaders.run();
        exchange.getResponse().beforeCommit(() -> {
            applyHeaders.run();
            return Mono.empty();
        });
    }

    private static String clientAddress(ServerWebExchange exchange) {
        InetSocketAddress remoteAddress = exchange.getRequest().getRemoteAddress();
        if (remoteAddress == null) return "unknown";
        InetAddress peer = remoteAddress.getAddress();
        if (peer != null && isPrivateProxy(peer)) {
            String forwardedFor = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
            if (forwardedFor != null && !forwardedFor.isBlank()) {
                String[] chain = forwardedFor.split(",");
                String client = chain[chain.length - 1].trim();
                if (!client.isBlank() && !"unknown".equalsIgnoreCase(client)) return client;
            }
        }
        return peer == null
                ? remoteAddress.getHostString()
                : peer.getHostAddress();
    }

    private static boolean isPrivateProxy(InetAddress address) {
        return address.isLoopbackAddress() || address.isSiteLocalAddress()
                || address.isLinkLocalAddress();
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

package com.smartecommerce.gateway.security;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class AccountStatusClient {
    private final WebClient client;

    public AccountStatusClient(@Value("${gateway.auth-service-url}") String authUrl) {
        this.client = WebClient.builder().baseUrl(authUrl).build();
    }

    public Mono<Boolean> active(String authorization) {
        return client.get().uri("/internal/auth/active").header(HttpHeaders.AUTHORIZATION, authorization)
                .exchangeToMono(response -> {
                    if (response.statusCode().is2xxSuccessful()) return response.releaseBody().thenReturn(true);
                    if (response.statusCode().value() == 401 || response.statusCode().value() == 403) {
                        return response.releaseBody().thenReturn(false);
                    }
                    return response.createException().flatMap(Mono::error);
                }).timeout(Duration.ofSeconds(3));
    }
}

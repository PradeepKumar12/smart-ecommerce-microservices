package com.smartecommerce.gateway.security;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import static org.junit.jupiter.api.Assertions.*;

class AccountStatusClientTest {
    @Test
    void checksAuthServiceAndReportsFailures() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger status = new AtomicInteger(204);
        AtomicReference<String> authorization = new AtomicReference<>();
        server.createContext("/internal/auth/active", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.sendResponseHeaders(status.get(), -1);
            exchange.close();
        });
        server.start();
        try {
            var client = new AccountStatusClient("http://127.0.0.1:" + server.getAddress().getPort());
            assertEquals(true, client.active("Bearer test-token").block());
            assertEquals("Bearer test-token", authorization.get());
            status.set(403);
            assertEquals(false, client.active("Bearer test-token").block());
            status.set(500);
            assertThrows(WebClientResponseException.class, () -> client.active("Bearer test-token").block());
        } finally {
            server.stop(0);
        }
    }
}

package com.smartecommerce.order.product;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProductCatalogClientTest {
    private static final String ID = "11111111-1111-1111-1111-111111111111";
    private HttpClient http;
    private ProductCatalogClient client;

    @BeforeEach
    void setUp() {
        http = mock(HttpClient.class);
        client = new ProductCatalogClient(URI.create("http://localhost:8082"), http,
                JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                        .build(), Duration.ofSeconds(2));
    }

    @Test
    void fetchesExactPriceAndSellerWithTimeout() throws Exception {
        respond(200, product("12345678901234567.89", "ACTIVE", ID));
        UUID correlation = UUID.randomUUID();
        ProductQuote quote = client.getActiveProduct(ID, correlation);
        assertEquals(new BigDecimal("12345678901234567.89"), quote.unitPrice());
        assertEquals("seller-1", quote.sellerId());
        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(request.capture(), any());
        assertEquals(URI.create("http://localhost:8082/api/products/" + ID),
                request.getValue().uri());
        assertEquals(Duration.ofSeconds(2), request.getValue().timeout().orElseThrow());
        assertEquals(correlation.toString(), request.getValue().headers()
                .firstValue("X-Correlation-Id").orElseThrow());
    }

    @Test
    void missingOrInactiveProductIsReported() throws Exception {
        respond(404, "");
        assertEquals(ProductLookupException.Reason.NOT_FOUND,
                assertThrows(ProductLookupException.class, () -> client.getActiveProduct(ID)).reason());
    }

    @Test
    void serverFailureIsReported() throws Exception {
        respond(503, "");
        assertEquals(ProductLookupException.Reason.UNAVAILABLE,
                assertThrows(ProductLookupException.class, () -> client.getActiveProduct(ID)).reason());
    }

    @Test
    void timeoutIsReported() throws Exception {
        when(http.send(any(), any())).thenThrow(new HttpTimeoutException("timeout"));
        assertEquals(ProductLookupException.Reason.UNAVAILABLE,
                assertThrows(ProductLookupException.class, () -> client.getActiveProduct(ID)).reason());
    }

    @Test
    void rejectsMalformedAndInconsistentResponses() throws Exception {
        for (String body : new String[] {
                "{", product("-1.00", "ACTIVE", ID), product("1.234", "ACTIVE", ID),
                product("100000000000000000.00", "ACTIVE", ID),
                product("1.00", "DISABLED", ID),
                product("1.00", "ACTIVE", "22222222-2222-2222-2222-222222222222")}) {
            respond(200, body);
            assertEquals(ProductLookupException.Reason.INVALID_RESPONSE,
                    assertThrows(ProductLookupException.class, () -> client.getActiveProduct(ID)).reason());
        }
    }

    @Test
    void rejectsUnsafeProductIdsAndUrls() {
        assertThrows(IllegalArgumentException.class, () -> client.getActiveProduct("../admin"));
        assertThrows(IllegalArgumentException.class, () -> new ProductCatalogClient(
                URI.create("http://user:pass@localhost"), Duration.ofSeconds(1), Duration.ofSeconds(1)));
        assertThrows(IllegalArgumentException.class, () -> new ProductCatalogClient(
                URI.create("http://localhost/path"), Duration.ofSeconds(1), Duration.ofSeconds(1)));
    }

    @Test
    void preservesInterruptedStatus() throws Exception {
        when(http.send(any(), any())).thenThrow(new InterruptedException());
        try {
            assertEquals(ProductLookupException.Reason.UNAVAILABLE,
                    assertThrows(ProductLookupException.class, () -> client.getActiveProduct(ID)).reason());
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
    }

    @SuppressWarnings("unchecked")
    private void respond(int status, String body) throws IOException, InterruptedException {
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(status);
        when(response.body()).thenReturn(body);
        when(http.<String>send(any(), any())).thenReturn(response);
    }

    private static String product(String price, String status, String id) {
        return "{\"id\":\"" + id + "\",\"sellerId\":\"seller-1\","
                + "\"name\":\"Keyboard\",\"price\":" + price + ",\"status\":\"" + status + "\"}";
    }
}

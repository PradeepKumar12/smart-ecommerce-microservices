package com.smartecommerce.order.dashboard;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class InventoryDashboardClientTest {
    @Test
    @SuppressWarnings("unchecked")
    void forwardsAuthenticationAndRejectsOtherSellerStock() throws Exception {
        HttpClient http = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(http.<String>send(any(), any())).thenReturn(response);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn(
                "{\"content\":[{\"productId\":\"p\",\"sellerId\":\"seller\",\"availableQuantity\":3,\"version\":1}],"
                        + "\"page\":0,\"size\":100,\"totalElements\":1,\"totalPages\":1}",
                "{\"content\":[{\"productId\":\"p\",\"sellerId\":\"other\",\"availableQuantity\":3,\"version\":1}],"
                        + "\"page\":0,\"size\":100,\"totalElements\":1,\"totalPages\":1}");
        var client = new InventoryDashboardClient(URI.create("http://localhost:8080"),
                JsonMapper.builder().build(), http);
        assertEquals(1, client.stock("seller", "Bearer token", true).content().size());
        ArgumentCaptor<HttpRequest> request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(http).send(request.capture(), any());
        assertEquals("/api/seller/stock/low", request.getValue().uri().getPath());
        assertEquals("page=0&size=100", request.getValue().uri().getQuery());
        assertEquals("Bearer token", request.getValue().headers().firstValue("Authorization").orElseThrow());
        assertThrows(InventoryLookupException.class, () -> client.stock("seller", "Bearer token", false));
    }
}

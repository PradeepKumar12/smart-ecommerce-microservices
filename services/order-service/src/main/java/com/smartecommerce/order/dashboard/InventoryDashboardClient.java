package com.smartecommerce.order.dashboard;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
public class InventoryDashboardClient {
    public record Stock(String productId, String sellerId, int availableQuantity, long version) {}
    public record StockPage(List<Stock> content, int page, int size, long totalElements, int totalPages) {}
    private final URI base;
    private final HttpClient http;
    private final JsonMapper json;

    @Autowired
    public InventoryDashboardClient(@Value("${inventory-service.gateway-url:http://localhost:8080}") URI base,
                                    JsonMapper json) {
        this(base, json, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build());
    }

    InventoryDashboardClient(URI base, JsonMapper json, HttpClient http) {
        if (base == null || !base.isAbsolute() || base.getHost() == null
                || !("http".equals(base.getScheme()) || "https".equals(base.getScheme()))
                || base.getUserInfo() != null || base.getQuery() != null || base.getFragment() != null
                || (base.getPath() != null && !base.getPath().isEmpty() && !"/".equals(base.getPath()))) {
            throw new IllegalArgumentException("Inventory gateway URL must be an HTTP(S) origin");
        }
        this.base = base;
        this.json = json;
        this.http = http;
    }

    public StockPage stock(String seller, String authorization, boolean low) {
        return stock(seller, authorization, low, 0, 100);
    }

    private StockPage stock(String seller, String authorization, boolean low, int page, int size) {
        String path = low ? "/api/seller/stock/low" : "/api/seller/stock";
        HttpRequest request = HttpRequest.newBuilder(base.resolve(path + "?page=" + page + "&size=" + size))
                .header("Authorization", authorization).timeout(Duration.ofSeconds(3)).GET().build();
        final HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new InventoryLookupException("Inventory request interrupted", exception);
        } catch (IOException exception) {
            throw new InventoryLookupException("Inventory service unavailable", exception);
        }
        if (response.statusCode() != 200) throw new InventoryLookupException("Inventory service returned an error");
        final StockPage stocks;
        try {
            stocks = json.readValue(response.body(), new TypeReference<>() {});
        } catch (tools.jackson.core.JacksonException exception) {
            throw new InventoryLookupException("Invalid inventory response", exception);
        }
        if (stocks == null || stocks.content() == null || stocks.page() != page || stocks.size() != size
                || stocks.totalElements() < stocks.content().size() || stocks.totalPages() < 0
                || stocks.content().stream().anyMatch(stock -> stock == null
                || !seller.equals(stock.sellerId()) || stock.productId() == null || stock.productId().isBlank()
                || stock.availableQuantity() < 0 || stock.version() < 0)) {
            throw new InventoryLookupException("Invalid inventory response");
        }
        return stocks;
    }
}

package com.smartecommerce.order.product;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Fetches an active product from the product service's public detail endpoint.
 * The caller must not trust a cart-supplied price or seller.
 */
public final class ProductCatalogClient {
    private final URI baseUri;
    private final HttpClient httpClient;
    private final JsonMapper jsonMapper;
    private final Duration requestTimeout;

    public ProductCatalogClient(URI baseUri, Duration connectTimeout, Duration requestTimeout) {
        this(baseUri, HttpClient.newBuilder().connectTimeout(connectTimeout).build(),
                JsonMapper.builder().enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS).build(),
                requestTimeout);
    }

    ProductCatalogClient(URI baseUri, HttpClient httpClient, JsonMapper jsonMapper,
                         Duration requestTimeout) {
        if (baseUri == null || !baseUri.isAbsolute()
                || !("http".equals(baseUri.getScheme()) || "https".equals(baseUri.getScheme()))
                || baseUri.getHost() == null || baseUri.getUserInfo() != null
                || baseUri.getQuery() != null || baseUri.getFragment() != null
                || (baseUri.getPath() != null && !baseUri.getPath().isEmpty()
                    && !"/".equals(baseUri.getPath()))) {
            throw new IllegalArgumentException("Product service URL must be an HTTP(S) origin");
        }
        if (requestTimeout == null || requestTimeout.isNegative() || requestTimeout.isZero()) {
            throw new IllegalArgumentException("Request timeout must be positive");
        }
        this.baseUri = baseUri;
        this.httpClient = httpClient;
        this.jsonMapper = jsonMapper;
        this.requestTimeout = requestTimeout;
    }

    public ProductQuote getActiveProduct(String productId) {
        return getActiveProduct(productId, UUID.randomUUID());
    }

    public ProductQuote getActiveProduct(String productId, UUID correlationId) {
        if (correlationId == null) throw new IllegalArgumentException("Correlation ID is required");
        final String normalizedId;
        try {
            normalizedId = UUID.fromString(productId).toString();
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new IllegalArgumentException("Invalid product ID", ex);
        }
        HttpRequest request = HttpRequest.newBuilder(baseUri.resolve("/api/products/" + normalizedId))
                .timeout(requestTimeout)
                .header("X-Correlation-Id", correlationId.toString())
                .GET()
                .build();
        final HttpResponse<String> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ProductLookupException(ProductLookupException.Reason.UNAVAILABLE,
                    "Product lookup interrupted", ex);
        } catch (IOException ex) {
            throw new ProductLookupException(ProductLookupException.Reason.UNAVAILABLE,
                    "Product service unavailable", ex);
        }
        if (response.statusCode() == 404) {
            throw new ProductLookupException(ProductLookupException.Reason.NOT_FOUND,
                    "Product not found or inactive");
        }
        if (response.statusCode() != 200) {
            throw new ProductLookupException(ProductLookupException.Reason.UNAVAILABLE,
                    "Product service returned HTTP " + response.statusCode());
        }
        try {
            JsonNode product = jsonMapper.readTree(response.body());
            String id = requiredText(product, "id");
            String sellerId = requiredText(product, "sellerId");
            String name = requiredText(product, "name");
            String status = requiredText(product, "status");
            JsonNode priceNode = product.get("price");
            if (!normalizedId.equals(id) || !"ACTIVE".equals(status)
                    || priceNode == null || !priceNode.isNumber()) {
                throw new IllegalArgumentException("Invalid product fields");
            }
            BigDecimal price = priceNode.decimalValue();
            if (price.signum() < 0 || price.scale() > 2
                    || price.setScale(2).precision() > 19) {
                throw new IllegalArgumentException("Invalid product price");
            }
            return new ProductQuote(id, sellerId, name, price);
        } catch (RuntimeException ex) {
            throw new ProductLookupException(ProductLookupException.Reason.INVALID_RESPONSE,
                    "Product service returned an invalid product", ex);
        }
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node == null ? null : node.get(field);
        if (value == null || !value.isString() || value.stringValue().isBlank()) {
            throw new IllegalArgumentException("Missing product field: " + field);
        }
        return value.stringValue();
    }
}

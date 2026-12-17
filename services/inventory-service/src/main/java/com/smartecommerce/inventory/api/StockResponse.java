package com.smartecommerce.inventory.api;

public record StockResponse(
        String productId,
        String sellerId,
        int availableQuantity,
        long version
) {
}

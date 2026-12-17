package com.smartecommerce.contracts.events;

public record StockReleased(
        String orderId,
        String productId,
        int quantity,
        String reason
) {
}

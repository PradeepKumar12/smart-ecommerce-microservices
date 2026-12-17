package com.smartecommerce.contracts.events;

public record StockReserved(
        String orderId,
        String productId,
        int quantity
) {
}

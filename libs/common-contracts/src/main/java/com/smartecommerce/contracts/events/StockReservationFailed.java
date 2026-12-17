package com.smartecommerce.contracts.events;

public record StockReservationFailed(
        String orderId,
        String productId,
        int requestedQuantity,
        String reason
) {
}

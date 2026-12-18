package com.smartecommerce.contracts.events;

import java.math.BigDecimal;
import java.util.List;

public record OrderPlaced(
        String orderId,
        String customerId,
        BigDecimal totalAmount,
        List<OrderItem> items
) {
}

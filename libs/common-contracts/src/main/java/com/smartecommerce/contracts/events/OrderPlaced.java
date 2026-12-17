package com.smartecommerce.contracts.events;

import java.math.BigDecimal;

public record OrderPlaced(
        String orderId,
        String customerId,
        BigDecimal totalAmount
) {
}

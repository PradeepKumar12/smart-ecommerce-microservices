package com.smartecommerce.contracts.events;

import java.math.BigDecimal;

public record ProductCreated(
        String productId,
        String sellerId,
        String name,
        BigDecimal price
) {
}

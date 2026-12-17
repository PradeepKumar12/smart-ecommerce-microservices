package com.smartecommerce.product.api;

import com.smartecommerce.product.domain.ProductStatus;

import java.math.BigDecimal;
import java.time.Instant;

public record ProductResponse(
        String id,
        String sellerId,
        String name,
        String description,
        BigDecimal price,
        ProductStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}

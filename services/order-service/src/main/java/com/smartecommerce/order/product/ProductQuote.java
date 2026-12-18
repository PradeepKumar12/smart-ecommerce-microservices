package com.smartecommerce.order.product;

import java.math.BigDecimal;

/** A point-in-time product price and seller for checkout. */
public record ProductQuote(String productId, String sellerId, String name, BigDecimal unitPrice) {
}

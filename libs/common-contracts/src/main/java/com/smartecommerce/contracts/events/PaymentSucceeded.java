package com.smartecommerce.contracts.events;

import java.math.BigDecimal;

public record PaymentSucceeded(
        String paymentId,
        String orderId,
        BigDecimal amount
) {
}

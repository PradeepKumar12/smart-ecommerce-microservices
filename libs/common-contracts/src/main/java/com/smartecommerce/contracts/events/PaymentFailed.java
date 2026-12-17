package com.smartecommerce.contracts.events;

import java.math.BigDecimal;

public record PaymentFailed(
        String paymentId,
        String orderId,
        BigDecimal amount,
        String reason
) {
}

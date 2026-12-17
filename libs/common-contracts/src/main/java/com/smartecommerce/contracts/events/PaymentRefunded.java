package com.smartecommerce.contracts.events;

import java.math.BigDecimal;

public record PaymentRefunded(
        String paymentId,
        String orderId,
        BigDecimal amount,
        String reason
) {
}

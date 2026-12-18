package com.smartecommerce.payment.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class PaymentModels {
    private PaymentModels() {}

    public enum Status {
        PENDING, SUCCESS, FAILED, REFUNDED
    }

    public record OrderSnapshot(
            String orderId,
            String customerId,
            BigDecimal amount,
            boolean stockReserved,
            boolean cancelled,
            String correlationId
    ) {}

    public record Payment(
            String id,
            String orderId,
            BigDecimal amount,
            Status status,
            String idempotencyKey,
            String failureReason,
            Instant createdAt,
            Instant updatedAt
    ) {
        public Payment withStatus(Status next, String key, String reason, Instant time) {
            return new Payment(id, orderId, amount, next, key, reason, createdAt, time);
        }

        public PaymentResponse response() {
            return new PaymentResponse(id, orderId, amount, status, idempotencyKey,
                    failureReason, createdAt, updatedAt);
        }
    }

    public record PaymentResponse(
            String paymentId,
            String orderId,
            BigDecimal amount,
            Status status,
            String idempotencyKey,
            String failureReason,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record IdempotencyRecord(String operation, String responsePayload) {}

    public record PendingOutbox(String eventId, String aggregateId, String topic, String payload) {}

    public record PaymentMonitor(String paymentId, String orderId, BigDecimal amount, Status status,
                                 Instant createdAt, Instant updatedAt) {}
    public record PaymentPage(List<PaymentMonitor> content, int page, int size, long totalElements, int totalPages) {}
}

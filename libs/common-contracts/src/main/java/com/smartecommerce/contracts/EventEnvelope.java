package com.smartecommerce.contracts;

import java.time.Instant;
import java.util.UUID;

public record EventEnvelope<T>(
        UUID eventId,
        String eventType,
        Instant occurredAt,
        UUID correlationId,
        int version,
        T payload
) {
}

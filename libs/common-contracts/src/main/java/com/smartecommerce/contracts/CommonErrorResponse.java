package com.smartecommerce.contracts;

import java.time.Instant;

public record CommonErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        String correlationId
) {
}

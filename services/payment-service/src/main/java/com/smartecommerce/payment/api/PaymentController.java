package com.smartecommerce.payment.api;

import com.smartecommerce.payment.model.PaymentModels.PaymentResponse;
import com.smartecommerce.payment.service.PaymentException;
import com.smartecommerce.payment.service.PaymentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PaymentController {
    public record RefundRequest(@NotBlank @Size(max = 500) String reason) {}

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    @PostMapping("/payments/orders/{orderId}")
    public ResponseEntity<PaymentResponse> initiate(
            @RequestHeader("X-User-Id") String userId,
            @RequestHeader("X-User-Role") String role,
            @PathVariable String orderId,
            @RequestHeader("Idempotency-Key") String key,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.initiate(userId, role, orderId, key, correlation(correlationId)));
    }

    @PostMapping("/payments/orders/{orderId}/retry")
    public PaymentResponse retry(
            @RequestHeader("X-User-Id") String userId,
            @RequestHeader("X-User-Role") String role,
            @PathVariable String orderId,
            @RequestHeader("Idempotency-Key") String key,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return service.retry(userId, role, orderId, key, correlation(correlationId));
    }

    @GetMapping("/payments/orders/{orderId}")
    public PaymentResponse get(
            @RequestHeader("X-User-Id") String userId,
            @RequestHeader("X-User-Role") String role,
            @PathVariable String orderId) {
        return service.getForCustomer(userId, role, orderId);
    }

    @PostMapping("/admin/payments/{paymentId}/refund")
    public PaymentResponse refund(
            @RequestHeader("X-User-Role") String role,
            @PathVariable String paymentId,
            @RequestHeader("Idempotency-Key") String key,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId,
            @Valid @RequestBody RefundRequest request) {
        return service.refund(role, paymentId, request.reason(), key, correlation(correlationId));
    }

    private UUID correlation(String value) {
        if (value == null || value.isBlank()) return UUID.randomUUID();
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            throw new PaymentException(PaymentException.Kind.BAD_REQUEST, "Invalid correlation ID");
        }
    }
}

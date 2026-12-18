package com.smartecommerce.payment.service;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.PaymentFailed;
import com.smartecommerce.contracts.events.PaymentRefunded;
import com.smartecommerce.contracts.events.PaymentSucceeded;
import com.smartecommerce.contracts.events.StockReserved;
import com.smartecommerce.contracts.events.StockReleaseRequested;
import com.smartecommerce.payment.model.PaymentModels.OrderSnapshot;
import com.smartecommerce.payment.model.PaymentModels.Payment;
import com.smartecommerce.payment.model.PaymentModels.PaymentResponse;
import com.smartecommerce.payment.model.PaymentModels.PaymentPage;
import com.smartecommerce.payment.model.PaymentModels.Status;
import com.smartecommerce.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.HashSet;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final BigDecimal MAX_MONEY = new BigDecimal("99999999999999999.99");
    private static final String ROLE_CUSTOMER = "ROLE_CUSTOMER";
    private static final String ROLE_ADMIN = "ROLE_ADMIN";
    private static final String SIMULATION_FAILURE = "SIMULATION_RULE_MATCHED";

    private final PaymentRepository repository;
    private final DeterministicPaymentSimulator simulator;
    private final JsonMapper json;

    public PaymentService(PaymentRepository repository,
                          DeterministicPaymentSimulator simulator,
                          JsonMapper json) {
        this.repository = repository;
        this.simulator = simulator;
        this.json = json;
    }

    @Transactional
    public void orderPlaced(EventEnvelope<OrderPlaced> event) {
        validateEnvelope(event, EventTypes.ORDER_PLACED);
        OrderPlaced order = event.payload();
        if (order == null || !validId(order.orderId()) || !validId(order.customerId())
                || order.items() == null || order.items().isEmpty()) {
            throw new IllegalArgumentException("Invalid order event");
        }
        BigDecimal amount = validMoney(order.totalAmount());
        var productIds = new HashSet<String>();
        for (var item : order.items()) {
            if (item == null || !validId(item.productId()) || item.quantity() <= 0
                    || !productIds.add(item.productId())) {
                throw new IllegalArgumentException("Invalid order item snapshot");
            }
        }
        if (!repository.markProcessed(event.eventId().toString(), event.eventType())) return;
        OrderPlaced snapshot = new OrderPlaced(order.orderId(), order.customerId(), amount, order.items());
        repository.saveOrderSnapshot(snapshot, event.correlationId().toString());
    }

    @Transactional
    public void stockReserved(EventEnvelope<StockReserved> event) {
        validateEnvelope(event, EventTypes.STOCK_RESERVED);
        StockReserved reservation = event.payload();
        if (reservation == null || !validId(reservation.orderId())
                || !validId(reservation.productId()) || reservation.quantity() <= 0) {
            throw new IllegalArgumentException("Invalid stock reservation event");
        }
        if (!repository.markProcessed(event.eventId().toString(), event.eventType())) return;
        repository.recordStockReserved(reservation);
    }

    @Transactional
    public void orderCancelled(EventEnvelope<OrderCancelled> event) {
        validateEnvelope(event, EventTypes.ORDER_CANCELLED);
        OrderCancelled order = event.payload();
        if (order == null || !validId(order.orderId())) {
            throw new IllegalArgumentException("Invalid order cancellation event");
        }
        if (!repository.markProcessed(event.eventId().toString(), event.eventType())) return;
        repository.findOrder(order.orderId(), true).orElseThrow(() ->
                new IllegalStateException("Cancellation refers to unknown order"));
        repository.markOrderCancelled(order);
        var existing = repository.findPaymentForOrder(order.orderId(), true);
        if (existing.isPresent()) {
            Payment payment = existing.get();
            if (payment.status() == Status.PENDING) {
                throw new IllegalStateException("Cancellation encountered a pending payment");
            }
            if (payment.status() == Status.SUCCESS) {
                Payment refunded = payment.withStatus(Status.REFUNDED,
                        payment.idempotencyKey(), null, Instant.now());
                repository.savePayment(refunded);
                EventEnvelope<PaymentRefunded> refund = envelope(EventTypes.PAYMENT_REFUNDED, event.correlationId(),
                        new PaymentRefunded(refunded.id(), refunded.orderId(), refunded.amount(), "ORDER_CANCELLED"));
                repository.appendOutbox(refund.eventId().toString(), refund.eventType(),
                        refunded.orderId(), json.writeValueAsString(refund));
            }
        }
        EventEnvelope<StockReleaseRequested> release = envelope(EventTypes.STOCK_RELEASE_REQUESTED,
                event.correlationId(), new StockReleaseRequested(order.orderId(), "ORDER_CANCELLED"));
        repository.appendOutbox(release.eventId().toString(), release.eventType(),
                order.orderId(), json.writeValueAsString(release));
    }

    @Transactional
    public PaymentResponse initiate(String customerId, String role, String orderId,
                                    String idempotencyKey, UUID correlationId) {
        requireCustomer(role);
        identity(customerId);
        if (!validId(orderId)) badRequest("Invalid order ID");
        String key = validKey(idempotencyKey);
        OrderSnapshot order = ownedOrder(orderId, customerId);
        var replay = replay(orderId, key, "INITIATE");
        if (replay != null) return replay;
        requireChargeable(order);
        if (repository.findPaymentForOrder(orderId, true).isPresent()) {
            conflict("Payment already exists; retry a failed payment instead");
        }
        Instant now = Instant.now();
        Payment pending = new Payment(UUID.randomUUID().toString(), orderId, order.amount(),
                Status.PENDING, key, null, now, now);
        repository.insertPayment(pending);
        return complete(pending, key, "INITIATE", correlationId);
    }

    @Transactional
    public PaymentResponse retry(String customerId, String role, String orderId,
                                 String idempotencyKey, UUID correlationId) {
        requireCustomer(role);
        identity(customerId);
        if (!validId(orderId)) badRequest("Invalid order ID");
        String key = validKey(idempotencyKey);
        OrderSnapshot order = ownedOrder(orderId, customerId);
        var replay = replay(orderId, key, "RETRY");
        if (replay != null) return replay;
        requireChargeable(order);
        Payment payment = repository.findPaymentForOrder(orderId, true).orElseThrow(() ->
                new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment not found"));
        if (payment.status() != Status.FAILED) conflict("Only failed payments can be retried");
        Payment pending = payment.withStatus(Status.PENDING, key, null, Instant.now());
        repository.savePayment(pending);
        return complete(pending, key, "RETRY", correlationId);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getForCustomer(String customerId, String role, String orderId) {
        requireCustomer(role);
        identity(customerId);
        if (!validId(orderId)) badRequest("Invalid order ID");
        OrderSnapshot order = repository.findOrder(orderId, false).orElseThrow(() ->
                new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment not found"));
        if (!order.customerId().equals(customerId)) {
            throw new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment not found");
        }

        return repository.findPaymentForOrder(orderId, false).map(Payment::response).orElseThrow(() ->
                new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment not found"));
    }

    @Transactional(readOnly = true)
    public PaymentPage monitor(String role, Status status, String orderId, int page, int size) {
        if (!ROLE_ADMIN.equals(role)) forbidden();
        if (page < 0 || size < 1 || size > 100 || (orderId != null && !validId(orderId))) {
            badRequest("Invalid payment filter or pagination");
        }
        return repository.monitor(status, orderId, page, size);
    }

    @Transactional
    public PaymentResponse refund(String role, String paymentId, String reason,
                                  String idempotencyKey, UUID correlationId) {
        if (!ROLE_ADMIN.equals(role)) forbidden();
        if (!validId(paymentId)) badRequest("Invalid payment ID");
        String key = validKey(idempotencyKey);
        if (reason == null || reason.isBlank() || reason.length() > 500) {
            badRequest("Refund reason must contain 1 to 500 characters");
        }
        Payment initial = repository.findPayment(paymentId, false).orElseThrow(() ->
                new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment not found"));
        repository.findOrder(initial.orderId(), true).orElseThrow(() ->
                new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment not found"));
        var replay = replay(initial.orderId(), key, "REFUND");
        if (replay != null) return replay;
        Payment payment = repository.findPayment(paymentId, true).orElseThrow(() ->
                new PaymentException(PaymentException.Kind.NOT_FOUND, "Payment not found"));
        if (payment.status() != Status.SUCCESS) conflict("Only successful payments can be refunded");
        Payment refunded = payment.withStatus(Status.REFUNDED, payment.idempotencyKey(), null, Instant.now());
        repository.savePayment(refunded);
        EventEnvelope<PaymentRefunded> event = envelope(EventTypes.PAYMENT_REFUNDED, correlationId,
                new PaymentRefunded(refunded.id(), refunded.orderId(), refunded.amount(), reason));
        repository.appendOutbox(event.eventId().toString(), event.eventType(),
                refunded.orderId(), json.writeValueAsString(event));
        repository.saveIdempotentResponse(refunded.orderId(), key, "REFUND", refunded.id(),
                json.writeValueAsString(refunded.response()));
        return refunded.response();
    }

    private PaymentResponse complete(Payment pending, String key, String operation, UUID correlationId) {
        boolean failed = simulator.shouldFail(key);
        Instant now = Instant.now();
        Payment completed = pending.withStatus(failed ? Status.FAILED : Status.SUCCESS,
                key, failed ? SIMULATION_FAILURE : null, now);
        repository.savePayment(completed);
        EventEnvelope<?> event;
        String eventType;
        if (failed) {
            eventType = EventTypes.PAYMENT_FAILED;
            event = envelope(eventType, correlationId,
                    new PaymentFailed(completed.id(), completed.orderId(), completed.amount(),
                            SIMULATION_FAILURE));
        } else {
            eventType = EventTypes.PAYMENT_SUCCEEDED;
            event = envelope(eventType, correlationId,
                    new PaymentSucceeded(completed.id(), completed.orderId(), completed.amount()));
        }
        repository.appendOutbox(event.eventId().toString(), eventType,
                completed.orderId(), json.writeValueAsString(event));
        String response = json.writeValueAsString(completed.response());
        repository.saveIdempotentResponse(completed.orderId(), key, operation, completed.id(), response);
        return completed.response();
    }

    private PaymentResponse replay(String orderId, String key, String operation) {
        return repository.findIdempotentResponse(orderId, key).map(record -> {
            if (!operation.equals(record.operation())) {
                conflict("Idempotency-Key was already used for a different payment operation");
            }
            return json.readValue(record.responsePayload(), PaymentResponse.class);
        }).orElse(null);
    }

    private OrderSnapshot ownedOrder(String orderId, String customerId) {
        OrderSnapshot order = repository.findOrder(orderId, true).orElseThrow(() ->
                new PaymentException(PaymentException.Kind.NOT_FOUND, "Order not found"));
        if (!order.customerId().equals(customerId)) {
            throw new PaymentException(PaymentException.Kind.NOT_FOUND, "Order not found");
        }
        return order;
    }

    private static void requireChargeable(OrderSnapshot order) {
        if (order.cancelled()) conflict("Cancelled orders cannot be paid");
        if (!order.stockReserved()) conflict("Payment is available only after all order stock is reserved");
    }

    private <T> EventEnvelope<T> envelope(String type, UUID correlationId, T payload) {
        UUID correlation = correlationId == null ? UUID.randomUUID() : correlationId;
        log.info("Recording payment event {} correlationId={}", type, correlation);
        return new EventEnvelope<>(UUID.randomUUID(), type, Instant.now(), correlation, 1, payload);
    }

    private static void validateEnvelope(EventEnvelope<?> event, String expectedType) {
        if (event == null || event.eventId() == null || event.occurredAt() == null
                || event.correlationId() == null || event.version() != 1
                || !expectedType.equals(event.eventType())) {
            throw new IllegalArgumentException("Invalid " + expectedType + " envelope");
        }
    }

    private static BigDecimal validMoney(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(MAX_MONEY) > 0) {
            throw new IllegalArgumentException("Order amount must be positive and within DECIMAL(19,2)");
        }
        try {
            return amount.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException exception) {
            throw new IllegalArgumentException("Order amount must have at most two decimal places", exception);
        }
    }

    private static String validKey(String key) {
        if (key == null || key.isBlank() || key.length() > 255) {
            badRequest("Idempotency-Key must contain 1 to 255 characters");
        }
        return key;
    }

    private static boolean validId(String value) {
        return value != null && !value.isBlank() && value.length() <= 36;
    }

    private static void identity(String value) {
        if (!validId(value)) badRequest("Invalid user identity");
    }

    private static void requireCustomer(String role) {
        if (!ROLE_CUSTOMER.equals(role)) forbidden();
    }

    private static void forbidden() {
        throw new PaymentException(PaymentException.Kind.FORBIDDEN, "Insufficient permissions");
    }

    private static void conflict(String message) {
        throw new PaymentException(PaymentException.Kind.CONFLICT, message);
    }

    private static void badRequest(String message) {
        throw new PaymentException(PaymentException.Kind.BAD_REQUEST, message);
    }
}

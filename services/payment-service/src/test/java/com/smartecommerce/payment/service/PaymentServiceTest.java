package com.smartecommerce.payment.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.events.OrderItem;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.payment.model.PaymentModels.IdempotencyRecord;
import com.smartecommerce.payment.model.PaymentModels.OrderSnapshot;
import com.smartecommerce.payment.model.PaymentModels.Payment;
import com.smartecommerce.payment.model.PaymentModels.PaymentResponse;
import com.smartecommerce.payment.model.PaymentModels.Status;
import com.smartecommerce.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class PaymentServiceTest {
    private static final String CUSTOMER = "customer-1";
    private static final String ORDER = "order-1";
    private static final UUID CORRELATION = UUID.randomUUID();

    private PaymentRepository repository;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        repository = org.mockito.Mockito.mock(PaymentRepository.class);
        service = new PaymentService(repository,
                new DeterministicPaymentSimulator("fail-"), JsonMapper.builder().build());
        when(repository.findOrder(eq(ORDER), eq(true))).thenReturn(Optional.of(
                new OrderSnapshot(ORDER, CUSTOMER, new BigDecimal("25.00"), true, false,
                        CORRELATION.toString())));
        when(repository.findIdempotentResponse(anyString(), anyString())).thenReturn(Optional.empty());
    }

    @Test
    void successfulPaymentUsesTheOrderSnapshotAndWritesSuccessOutbox() {
        when(repository.findPaymentForOrder(ORDER, true)).thenReturn(Optional.empty());
        PaymentResponse result = service.initiate(CUSTOMER, "ROLE_CUSTOMER",
                ORDER, "success-1", CORRELATION);

        assertEquals(Status.SUCCESS, result.status());
        assertEquals(new BigDecimal("25.00"), result.amount());
        verify(repository).insertPayment(any(Payment.class));
        verify(repository).appendOutbox(anyString(), eq(EventTypes.PAYMENT_SUCCEEDED),
                eq(ORDER), anyString());
        verify(repository).saveIdempotentResponse(eq(ORDER), eq("success-1"), eq("INITIATE"),
                eq(result.paymentId()), anyString());
    }

    @Test
    void deterministicFailureCanBeRetriedAndPublishesBothOutcomes() {
        when(repository.findPaymentForOrder(ORDER, true)).thenReturn(Optional.empty());
        PaymentResponse failed = service.initiate(CUSTOMER, "ROLE_CUSTOMER",
                ORDER, "fail-first", CORRELATION);
        org.mockito.ArgumentCaptor<Payment> inserted =
                org.mockito.ArgumentCaptor.forClass(Payment.class);
        verify(repository).insertPayment(inserted.capture());
        Payment storedFailure = inserted.getValue().withStatus(Status.FAILED,
                "fail-first", "SIMULATION_RULE_MATCHED", Instant.now());
        when(repository.findPaymentForOrder(ORDER, true)).thenReturn(Optional.of(storedFailure));
        PaymentResponse retried = service.retry(CUSTOMER, "ROLE_CUSTOMER",
                ORDER, "retry-success", CORRELATION);

        assertEquals(Status.FAILED, failed.status());
        assertEquals(Status.SUCCESS, retried.status());
        assertEquals(failed.paymentId(), retried.paymentId());
        verify(repository).appendOutbox(anyString(), eq(EventTypes.PAYMENT_FAILED), eq(ORDER), anyString());
        verify(repository).appendOutbox(anyString(), eq(EventTypes.PAYMENT_SUCCEEDED), eq(ORDER), anyString());
    }

    @Test
    void sameIdempotencyKeyReplaysTheOriginalSnapshotWithoutAnotherCharge() {
        PaymentResponse original = response(Status.FAILED, "fail-original");
        when(repository.findIdempotentResponse(ORDER, "fail-original"))
                .thenReturn(Optional.of(new IdempotencyRecord(
                        "INITIATE", JsonMapper.builder().build().writeValueAsString(original))));

        PaymentResponse replayed = service.initiate(CUSTOMER, "ROLE_CUSTOMER",
                ORDER, "fail-original", CORRELATION);

        assertEquals(original, replayed);
        verify(repository, never()).insertPayment(any(Payment.class));
        verify(repository, never()).appendOutbox(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void refundIsAdminOnlySuccessfulOnlyAndIdempotent() {
        Payment success = payment(Status.SUCCESS, "success-1");
        when(repository.findPayment("payment-1", false)).thenReturn(Optional.of(success));
        when(repository.findPayment("payment-1", true)).thenReturn(Optional.of(success));
        when(repository.findOrder(ORDER, true)).thenReturn(Optional.of(
                new OrderSnapshot(ORDER, CUSTOMER, new BigDecimal("25.00"), true, false,
                        CORRELATION.toString())));

        PaymentResponse result = service.refund("ROLE_ADMIN", "payment-1",
                "customer request", "refund-1", CORRELATION);

        assertEquals(Status.REFUNDED, result.status());
        verify(repository).appendOutbox(anyString(), eq(EventTypes.PAYMENT_REFUNDED),
                eq(ORDER), anyString());
        verify(repository).saveIdempotentResponse(eq(ORDER), eq("refund-1"), eq("REFUND"),
                eq("payment-1"), anyString());
        assertThrows(PaymentException.class, () -> service.refund("ROLE_CUSTOMER",
                "payment-1", "reason", "refund-2", CORRELATION));
        when(repository.findPayment("payment-2", false)).thenReturn(Optional.of(payment(Status.FAILED, "fail-2")));
        assertThrows(PaymentException.class, () -> service.refund("ROLE_ADMIN",
                "payment-2", "reason", "refund-3", CORRELATION));
    }

    @Test
    void rejectsWrongOwnerUnreservedOrdersInvalidTransitionsAndAmounts() {
        when(repository.findOrder("other-order", true)).thenReturn(Optional.of(
                new OrderSnapshot("other-order", "another-customer", new BigDecimal("10.00"),
                        true, false, CORRELATION.toString())));
        assertEquals(PaymentException.Kind.NOT_FOUND, assertThrows(PaymentException.class, () ->
                service.initiate(CUSTOMER, "ROLE_CUSTOMER", "other-order", "key", CORRELATION)).kind());

        when(repository.findOrder("not-ready", true)).thenReturn(Optional.of(
                new OrderSnapshot("not-ready", CUSTOMER, new BigDecimal("10.00"),
                        false, false, CORRELATION.toString())));
        assertEquals(PaymentException.Kind.CONFLICT, assertThrows(PaymentException.class, () ->
                service.initiate(CUSTOMER, "ROLE_CUSTOMER", "not-ready", "key", CORRELATION)).kind());

        when(repository.findPaymentForOrder(ORDER, true)).thenReturn(Optional.of(payment(Status.SUCCESS, "success")));
        assertEquals(PaymentException.Kind.CONFLICT, assertThrows(PaymentException.class, () ->
                service.retry(CUSTOMER, "ROLE_CUSTOMER", ORDER, "retry", CORRELATION)).kind());

        EventEnvelope<OrderPlaced> invalid = new EventEnvelope<>(UUID.randomUUID(), EventTypes.ORDER_PLACED,
                Instant.now(), CORRELATION, 1, new OrderPlaced(ORDER, CUSTOMER,
                new BigDecimal("10.001"), List.of(new OrderItem("product-1", 1))));
        assertThrows(IllegalArgumentException.class, () -> service.orderPlaced(invalid));
    }

    @Test
    void consumesOrderAndReservationEventsIdempotently() {
        EventEnvelope<OrderPlaced> placed = new EventEnvelope<>(UUID.randomUUID(), EventTypes.ORDER_PLACED,
                Instant.now(), CORRELATION, 1, new OrderPlaced(ORDER, CUSTOMER,
                new BigDecimal("25.00"), List.of(new OrderItem("product-1", 2))));
        EventEnvelope<com.smartecommerce.contracts.events.StockReserved> reserved = new EventEnvelope<>(
                UUID.randomUUID(), EventTypes.STOCK_RESERVED, Instant.now(), CORRELATION, 1,
                new com.smartecommerce.contracts.events.StockReserved(ORDER, "product-1", 2));
        when(repository.markProcessed(anyString(), anyString())).thenReturn(true, true);

        service.orderPlaced(placed);
        service.stockReserved(reserved);

        verify(repository).saveOrderSnapshot(any(OrderPlaced.class), eq(CORRELATION.toString()));
        verify(repository).recordStockReserved(reserved.payload());
    }

    @Test
    void canceledOrdersCannotBeCharged() {
        when(repository.findOrder("cancelled-order", true)).thenReturn(Optional.of(
                new OrderSnapshot("cancelled-order", CUSTOMER, new BigDecimal("10.00"),
                        true, true, CORRELATION.toString())));
        assertEquals(PaymentException.Kind.CONFLICT, assertThrows(PaymentException.class, () ->
                service.initiate(CUSTOMER, "ROLE_CUSTOMER",
                        "cancelled-order", "key", CORRELATION)).kind());

        EventEnvelope<OrderCancelled> cancellation = new EventEnvelope<>(UUID.randomUUID(),
                EventTypes.ORDER_CANCELLED, Instant.now(), CORRELATION, 1,
                new OrderCancelled(ORDER, "CUSTOMER_CANCELLED"));
        when(repository.markProcessed(anyString(), anyString())).thenReturn(true);
        service.orderCancelled(cancellation);
        verify(repository).markOrderCancelled(cancellation.payload());
        verify(repository).appendOutbox(anyString(), eq(EventTypes.STOCK_RELEASE_REQUESTED),
                eq(ORDER), anyString());
    }

    @Test
    void cancellationRefundsSuccessfulPaymentBeforeRequestingStockRelease() {
        when(repository.markProcessed(anyString(), anyString())).thenReturn(true, false);
        when(repository.findPaymentForOrder(ORDER, true))
                .thenReturn(Optional.of(payment(Status.SUCCESS, "success-1")));
        EventEnvelope<OrderCancelled> cancellation = new EventEnvelope<>(UUID.randomUUID(),
                EventTypes.ORDER_CANCELLED, Instant.now(), CORRELATION, 1,
                new OrderCancelled(ORDER, "CUSTOMER_CANCELLED"));
        service.orderCancelled(cancellation);
        service.orderCancelled(cancellation);
        var order = org.mockito.Mockito.inOrder(repository);
        order.verify(repository).savePayment(org.mockito.ArgumentMatchers.argThat(
                payment -> payment.status() == Status.REFUNDED));
        order.verify(repository).appendOutbox(anyString(), eq(EventTypes.PAYMENT_REFUNDED), eq(ORDER), anyString());
        order.verify(repository).appendOutbox(anyString(), eq(EventTypes.STOCK_RELEASE_REQUESTED),
                eq(ORDER), anyString());
        verify(repository, org.mockito.Mockito.times(1)).savePayment(any());
    }

    private Payment payment(Status status, String key) {
        Instant now = Instant.now();
        return new Payment("payment-1", ORDER, new BigDecimal("25.00"),
                status, key, status == Status.FAILED ? "SIMULATION_RULE_MATCHED" : null, now, now);
    }

    private PaymentResponse response(Status status, String key) {
        return payment(status, key).response();
    }
}

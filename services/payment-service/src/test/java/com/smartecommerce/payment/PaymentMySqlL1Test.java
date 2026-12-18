package com.smartecommerce.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.events.OrderItem;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.StockReserved;
import com.smartecommerce.payment.model.PaymentModels.PaymentResponse;
import com.smartecommerce.payment.model.PaymentModels.Status;
import com.smartecommerce.payment.service.PaymentException;
import com.smartecommerce.payment.service.PaymentService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {
        "spring.kafka.listener.auto-startup=false",
        "outbox.enabled=false"
})
@Tag("Layer1")
class PaymentMySqlL1Test {
    private static final String ORDER = "order-1";
    private static final String CUSTOMER = "customer-1";
    private static final UUID CORRELATION = UUID.randomUUID();

    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("payment_test")
            .withUsername("payment")
            .withPassword("payment");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
    }

    @Autowired PaymentService service;
    @Autowired JdbcTemplate db;

    @BeforeEach
    void cleanDatabase() {
        db.update("DELETE FROM payment_idempotency");
        db.update("DELETE FROM processed_events");
        db.update("DELETE FROM outbox_events");
        db.update("DELETE FROM payments");
        db.update("DELETE FROM stock_reservations");
        db.update("DELETE FROM payment_order_items");
        db.update("DELETE FROM payment_orders");
    }

    @Test
    void failedPaymentCanRetryAndRefundWithDurableIdempotency() {
        prepareOrder();
        PaymentResponse failed = service.initiate(CUSTOMER, "ROLE_CUSTOMER",
                ORDER, "fail-card", CORRELATION);
        PaymentResponse replayedFailure = service.initiate(CUSTOMER, "ROLE_CUSTOMER",
                ORDER, "fail-card", CORRELATION);
        assertEquals(Status.FAILED, failed.status());
        assertEquals(failed, replayedFailure);

        PaymentResponse succeeded = service.retry(CUSTOMER, "ROLE_CUSTOMER",
                ORDER, "retry-card", CORRELATION);
        assertEquals(Status.SUCCESS, succeeded.status());
        assertEquals(failed.paymentId(), succeeded.paymentId());

        PaymentResponse refunded = service.refund("ROLE_ADMIN", succeeded.paymentId(),
                "test refund", "refund-1", CORRELATION);
        PaymentResponse refundReplay = service.refund("ROLE_ADMIN", succeeded.paymentId(),
                "test refund", "refund-1", CORRELATION);
        assertEquals(Status.REFUNDED, refunded.status());
        assertEquals(refunded, refundReplay);
        assertEquals(3, count("SELECT COUNT(*) FROM outbox_events"));
        assertEquals(3, count("SELECT COUNT(*) FROM payment_idempotency"));
    }

    @Test
    void concurrentDuplicateRequestsCreateOnePaymentAndOneOutboxEvent() throws Exception {
        prepareOrder();
        var executor = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            var one = executor.submit(() -> payAfterLatch(start));
            var two = executor.submit(() -> payAfterLatch(start));
            start.countDown();
            PaymentResponse first = one.get();
            PaymentResponse second = two.get();
            assertEquals(first.paymentId(), second.paymentId());
            assertEquals(first, second);
            assertEquals(1, count("SELECT COUNT(*) FROM payments"));
            assertEquals(1, count("SELECT COUNT(*) FROM payment_idempotency"));
            assertEquals(1, count("SELECT COUNT(*) FROM outbox_events"));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void ownershipStockGateAndInvalidStateTransitionsAreEnforced() {
        prepareOrder();
        assertEquals(PaymentException.Kind.NOT_FOUND, assertThrows(PaymentException.class, () ->
                service.initiate("someone-else", "ROLE_CUSTOMER", ORDER, "owned-key", CORRELATION)).kind());
        PaymentResponse payment = service.initiate(CUSTOMER, "ROLE_CUSTOMER",
                ORDER, "success-key", CORRELATION);
        assertEquals(Status.SUCCESS, payment.status());
        assertEquals(PaymentException.Kind.CONFLICT, assertThrows(PaymentException.class, () ->
                service.retry(CUSTOMER, "ROLE_CUSTOMER", ORDER, "retry-key", CORRELATION)).kind());
        assertEquals(PaymentException.Kind.FORBIDDEN, assertThrows(PaymentException.class, () ->
                service.refund("ROLE_CUSTOMER", payment.paymentId(), "unauthorized",
                        "wrong-role", CORRELATION)).kind());
    }

    @Test
    void cancellationRefundsBeforeRequestingStockReleaseAndIsIdempotent() {
        prepareOrder();
        PaymentResponse payment = service.initiate(CUSTOMER, "ROLE_CUSTOMER",
                ORDER, "success-key", CORRELATION);
        EventEnvelope<OrderCancelled> cancelled = new EventEnvelope<>(UUID.randomUUID(),
                EventTypes.ORDER_CANCELLED, Instant.now(), CORRELATION, 1,
                new OrderCancelled(ORDER, "CUSTOMER_CANCELLED"));
        service.orderCancelled(cancelled);
        service.orderCancelled(cancelled);
        assertEquals("REFUNDED", db.queryForObject("SELECT status FROM payments WHERE id=?",
                String.class, payment.paymentId()));
        assertEquals(List.of(EventTypes.PAYMENT_SUCCEEDED, EventTypes.PAYMENT_REFUNDED,
                        EventTypes.STOCK_RELEASE_REQUESTED),
                db.queryForList("SELECT event_type FROM outbox_events WHERE aggregate_id=? ORDER BY aggregate_sequence",
                        String.class, ORDER));
    }

    private PaymentResponse payAfterLatch(CountDownLatch start) throws InterruptedException {
        start.await();
        return service.initiate(CUSTOMER, "ROLE_CUSTOMER", ORDER, "concurrent-key", CORRELATION);
    }

    private void prepareOrder() {
        service.orderPlaced(new EventEnvelope<>(UUID.randomUUID(), EventTypes.ORDER_PLACED,
                Instant.now(), CORRELATION, 1, new OrderPlaced(ORDER, CUSTOMER,
                new BigDecimal("19.99"), List.of(new OrderItem("product-1", 2)))));
        service.stockReserved(new EventEnvelope<>(UUID.randomUUID(), EventTypes.STOCK_RESERVED,
                Instant.now(), CORRELATION, 1, new StockReserved(ORDER, "product-1", 2)));
    }

    private Integer count(String sql) {
        return db.queryForObject(sql, Integer.class);
    }
}

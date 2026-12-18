package com.smartecommerce.order;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.events.PaymentRefunded;
import com.smartecommerce.contracts.events.PaymentSucceeded;
import com.smartecommerce.order.outbox.OutboxPublisher;
import com.smartecommerce.order.product.ProductCatalogClient;
import com.smartecommerce.order.product.ProductQuote;
import com.smartecommerce.order.service.OrderService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Only run against a disposable, isolated MySQL schema: this test deletes data. */
@EnabledIfEnvironmentVariable(named = "ORDER_LOCAL_TEST_DB_URL", matches = ".+")
@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
class OrderLocalMySqlTest {
    private static final String A = "11111111-1111-1111-1111-111111111111";
    private static final String B = "22222222-2222-2222-2222-222222222222";

    @DynamicPropertySource
    static void dbProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("ORDER_LOCAL_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> "root");
        registry.add("spring.datasource.password", () -> "");
    }

    @Autowired OrderService service;
    @Autowired JdbcTemplate db;
    @MockitoBean ProductCatalogClient catalog;
    @MockitoBean OutboxPublisher publisher;
    @MockitoBean KafkaTemplate<String, String> kafka;

    @BeforeEach
    void clean() {
        db.update("DELETE FROM seller_refunds");
        db.update("DELETE FROM processed_events");
        db.update("DELETE FROM outbox_events");
        db.update("DELETE FROM order_items");
        db.update("DELETE FROM orders");
        db.update("DELETE FROM cart_items");
        db.update("DELETE FROM carts");
        reset(catalog);
        when(catalog.getActiveProduct(eq(A), any())).thenReturn(new ProductQuote(A, "seller-a", "A", new BigDecimal("1.00")));
        when(catalog.getActiveProduct(eq(B), any())).thenReturn(new ProductQuote(B, "seller-b", "B", new BigDecimal("2.00")));
    }

    @Test
    void checkoutRollbackRestoresCartAfterOutboxFailure() {
        service.add("customer", A, 1);
        db.execute("CREATE TRIGGER reject_test_outbox BEFORE INSERT ON outbox_events FOR EACH ROW "
                + "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test outbox failure'");
        try {
            assertThrows(DataAccessException.class, () -> service.checkout("customer", null));
            assertEquals(1, service.cart("customer").size());
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM orders", Integer.class));
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM order_items", Integer.class));
        } finally {
            db.execute("DROP TRIGGER reject_test_outbox");
        }
    }

    @Test
    void paidRefundDuplicateAndCancellationAffectSalesCorrectly() {
        service.add("customer", A, 1);
        service.add("customer", B, 1);
        var order = service.checkout("customer", null);
        assertTrue(service.cart("customer").isEmpty());
        assertEquals(order.id(), service.history("customer", 0, 20).content().getFirst().id());
        assertEquals(1, service.history("customer", 0, 20).totalElements());
        assertEquals(0, service.sales("seller-a").totalOrders());
        UUID correlation = UUID.randomUUID();
        service.paymentSucceeded(new EventEnvelope<>(UUID.randomUUID(), EventTypes.PAYMENT_SUCCEEDED,
                Instant.now(), correlation, 1, new PaymentSucceeded("payment", order.id(), new BigDecimal("3.00"))));
        var refund = new EventEnvelope<>(UUID.randomUUID(), EventTypes.PAYMENT_REFUNDED, Instant.now(),
                correlation, 1, new PaymentRefunded("payment", order.id(), new BigDecimal("1.00"), "test"));
        service.paymentRefunded(refund);
        service.paymentRefunded(refund);
        assertEquals(new BigDecimal("0.33"), service.sales("seller-a").refunds());
        assertEquals(new BigDecimal("0.67"), service.sales("seller-b").refunds());
        assertEquals(new BigDecimal("0.67"), service.sales("seller-a").netRevenue());
        assertEquals(1, service.sales("seller-a").totalOrders());
        service.cancel("customer", order.id(), null);
        assertEquals(0, service.sales("seller-a").totalOrders());
        assertEquals(0, service.sales("seller-b").totalOrders());
        assertEquals(3, db.queryForObject("SELECT COUNT(*) FROM outbox_events", Integer.class));
    }

    @Test
    void simultaneousCheckoutsCreateOnlyOneOrder() throws Exception {
        service.add("customer", A, 1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            var one = executor.submit(() -> {
                start.await();
                try { service.checkout("customer", null); return true; }
                catch (com.smartecommerce.order.service.OrderException ex) { return false; }
            });
            var two = executor.submit(() -> {
                start.await();
                try { service.checkout("customer", null); return true; }
                catch (com.smartecommerce.order.service.OrderException ex) { return false; }
            });
            start.countDown();
            assertNotEquals(one.get(), two.get());
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM orders", Integer.class));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void outboxPublishesOnlyTheEarliestPendingEventForAnOrder() throws Exception {
        service.add("customer", A, 1);
        var order = service.checkout("customer", null);
        service.cancel("customer", order.id(), null);
        when(kafka.send(anyString(), anyString(), anyString()))
                .thenReturn(java.util.concurrent.CompletableFuture.completedFuture(null));
        var outbox = new OutboxPublisher(db, kafka, 1000);
        outbox.publish();
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE published_at IS NOT NULL", Integer.class));
        outbox.publish();
        assertEquals(2, db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE published_at IS NOT NULL", Integer.class));
        var messages = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(kafka, times(2)).send(eq("ecommerce.orders"), eq(order.id()), messages.capture());
        assertTrue(messages.getAllValues().get(0).contains("OrderPlaced"));
        assertTrue(messages.getAllValues().get(1).contains("OrderCancelled"));
    }
}

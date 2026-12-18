package com.smartecommerce.order;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.PaymentRefunded;
import com.smartecommerce.contracts.events.PaymentSucceeded;
import com.smartecommerce.contracts.events.StockReservationFailed;
import com.smartecommerce.order.model.OrderModels.Order;
import com.smartecommerce.order.model.OrderModels.Status;
import com.smartecommerce.order.product.ProductCatalogClient;
import com.smartecommerce.order.product.ProductQuote;
import com.smartecommerce.order.service.OrderService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@Tag("Layer1")
class OrderInfrastructureL1Test {
    private static final String PRODUCT_A = "11111111-1111-1111-1111-111111111111";
    private static final String PRODUCT_B = "22222222-2222-2222-2222-222222222222";

    @Container static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4");
    @Container static final KafkaContainer KAFKA =
            new KafkaContainer(DockerImageName.parse("apache/kafka-native:3.9.1"));

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
    }

    @Autowired OrderService service;
    @Autowired JdbcTemplate db;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired JsonMapper json;
    @MockitoBean ProductCatalogClient catalog;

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
        when(catalog.getActiveProduct(eq(PRODUCT_A), any())).thenReturn(
                new ProductQuote(PRODUCT_A, "seller-a", "A", new BigDecimal("1.00")));
        when(catalog.getActiveProduct(eq(PRODUCT_B), any())).thenReturn(
                new ProductQuote(PRODUCT_B, "seller-b", "B", new BigDecimal("2.00")));
    }

    @Test
    void outboxFailureRollsBackOrderItemsAndCartClear() {
        service.add("customer", PRODUCT_A, 1);
        db.execute("CREATE TRIGGER reject_test_outbox BEFORE INSERT ON outbox_events FOR EACH ROW "
                + "SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='test outbox failure'");
        try {
            assertThrows(DataAccessException.class, () -> service.checkout("customer", null));
            assertEquals(1, service.cart("customer").size());
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM orders", Integer.class));
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM order_items", Integer.class));
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM outbox_events", Integer.class));
        } finally {
            db.execute("DROP TRIGGER reject_test_outbox");
        }
    }

    @Test
    void kafkaPaymentRefundDuplicateAndCancellationUpdateSellerSales() throws Exception {
        service.add("customer", PRODUCT_A, 1);
        service.add("customer", PRODUCT_B, 1);
        Order order = service.checkout("customer", null);
        assertTrue(service.cart("customer").isEmpty());
        await(() -> {
            Integer count = db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE aggregate_id=? AND published_at IS NOT NULL",
                    Integer.class, order.id());
            return count != null && count > 0;
        });
        assertEquals(0, service.sales("seller-a").totalOrders());
        UUID correlation = UUID.randomUUID();
        var paid = new EventEnvelope<>(UUID.randomUUID(), EventTypes.PAYMENT_SUCCEEDED,
                Instant.now(), correlation, 1, new PaymentSucceeded("payment", order.id(), new BigDecimal("3.00")));
        kafka.send(TopicConstants.PAYMENTS_TOPIC, order.id(), json.writeValueAsString(paid)).get(10, TimeUnit.SECONDS);
        await(() -> service.details("customer", order.id()).paid());
        assertEquals(Status.CONFIRMED, service.details("customer", order.id()).status());
        var refund = new EventEnvelope<>(UUID.randomUUID(), EventTypes.PAYMENT_REFUNDED, Instant.now(),
                correlation, 1, new PaymentRefunded("payment", order.id(), new BigDecimal("1.00"), "test"));
        String payload = json.writeValueAsString(refund);
        kafka.send(TopicConstants.PAYMENTS_TOPIC, order.id(), payload).get(10, TimeUnit.SECONDS);
        kafka.send(TopicConstants.PAYMENTS_TOPIC, order.id(), payload).get(10, TimeUnit.SECONDS);
        await(() -> service.sales("seller-a").refunds().compareTo(new BigDecimal("0.33")) == 0);
        assertEquals(new BigDecimal("0.67"), service.sales("seller-b").refunds());
        assertEquals(1, service.platformSales().totalOrders());
        assertEquals(new BigDecimal("3.00"), service.platformSales().gross());
        assertEquals(new BigDecimal("1.00"), service.platformSales().refunds());
        assertEquals(new BigDecimal("2.00"), service.platformSales().netRevenue());
        assertEquals(new BigDecimal("0.67"), service.sales("seller-a").netRevenue());
        assertEquals(new BigDecimal("1.33"), service.sales("seller-b").netRevenue());
        service.cancel("customer", order.id(), null);
        assertEquals(0, service.sales("seller-a").totalOrders());
        assertEquals(0, service.sales("seller-b").totalOrders());
        assertEquals(0, service.platformSales().totalOrders());
    }

    @Test
    void kafkaReservationFailureCancelsOrderOnce() throws Exception {
        service.add("customer", PRODUCT_A, 1);
        Order order = service.checkout("customer", null);
        var failure = new EventEnvelope<>(UUID.randomUUID(), EventTypes.STOCK_RESERVATION_FAILED,
                Instant.now(), UUID.randomUUID(), 1,
                new StockReservationFailed(order.id(), PRODUCT_A, 1, "Insufficient stock"));
        String payload = json.writeValueAsString(failure);
        kafka.send(TopicConstants.INVENTORY_TOPIC, order.id(), payload).get(10, TimeUnit.SECONDS);
        kafka.send(TopicConstants.INVENTORY_TOPIC, order.id(), payload).get(10, TimeUnit.SECONDS);
        await(() -> service.details("customer", order.id()).status() == Status.CANCELLED);
        await(() -> db.queryForObject("SELECT COUNT(*) FROM processed_events WHERE event_id=?",
                Integer.class, failure.eventId().toString()) == 1);
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE aggregate_id=? AND event_type=?",
                Integer.class, order.id(), EventTypes.ORDER_CANCELLED));
    }

    @Test
    void sellerOrdersOnlyExposeThatSellersItems() {
        service.add("customer", PRODUCT_A, 1);
        service.add("customer", PRODUCT_B, 1);
        Order order = service.checkout("customer", null);
        var sellerA = service.sellerOrders("seller-a", 0, 20);
        assertEquals(1, sellerA.totalElements());
        assertEquals(order.id(), sellerA.content().getFirst().id());
        assertEquals(1, sellerA.content().getFirst().items().size());
        assertEquals(PRODUCT_A, sellerA.content().getFirst().items().getFirst().productId());
        assertEquals(0, service.sellerOrders("other-seller", 0, 20).totalElements());
        assertEquals(1, service.adminOrders(Status.PENDING, false, 0, 20).totalElements());
        assertEquals(0, service.adminOrders(Status.PENDING, true, 0, 20).totalElements());
    }

    @Test
    void expiredPendingOrderIsCancelledOnce() {
        service.add("customer", PRODUCT_A, 1);
        UUID correlation = UUID.randomUUID();
        Order order = service.checkout("customer", correlation.toString());
        db.update("UPDATE orders SET created_at=UTC_TIMESTAMP(6) - INTERVAL 1 HOUR WHERE id=?", order.id());
        service.cancelExpired(Duration.ofMinutes(15));
        service.cancelExpired(Duration.ofMinutes(15));
        assertEquals(Status.CANCELLED, service.details("customer", order.id()).status());
        assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE aggregate_id=? AND event_type=? "
                        + "AND payload LIKE ?", Integer.class, order.id(), EventTypes.ORDER_CANCELLED,
                "%" + correlation + "%"));
    }

    @Test
    void simultaneousCheckoutsCannotCreateTwoOrdersFromOneCart() throws Exception {
        service.add("customer", PRODUCT_A, 1);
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
            assertNotEquals(one.get(15, TimeUnit.SECONDS), two.get(15, TimeUnit.SECONDS));
            assertEquals(1, db.queryForObject("SELECT COUNT(*) FROM orders", Integer.class));
        } finally {
            executor.shutdownNow();
        }
    }

    private static void await(java.util.function.BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(100);
        }
        fail("Timed out waiting for Kafka processing");
    }
}

package com.smartecommerce.inventory.service;

import com.smartecommerce.contracts.events.OrderItem;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.ProductCreated;
import com.smartecommerce.inventory.InventoryApplication;
import com.smartecommerce.inventory.domain.ProcessedEventRepository;
import com.smartecommerce.inventory.domain.ReservationRepository;
import com.smartecommerce.inventory.domain.StockEntity;
import com.smartecommerce.inventory.domain.StockRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import com.smartecommerce.inventory.outbox.OutboxPublisher;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = InventoryApplication.class)
@Tag("Layer1")
class InventoryConcurrencyL1Test {
    @Container
    static final MySQLContainer<?> MYSQL =
            new MySQLContainer<>("mysql:8.4");

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", MYSQL::getJdbcUrl);
        registry.add("spring.datasource.username", MYSQL::getUsername);
        registry.add("spring.datasource.password", MYSQL::getPassword);
        registry.add("spring.kafka.bootstrap-servers",
                () -> "localhost:9092");
    }

    @Autowired
    private InventoryService inventoryService;
    @Autowired
    private StockRepository stockRepository;
    @Autowired
    private ReservationRepository reservationRepository;
    @Autowired
    private ProcessedEventRepository processedEvents;
    @Autowired
    private JdbcTemplate db;
    @MockitoBean
    private OutboxPublisher publisher;

    @Test
    void lastUnitsCannotBeOversold() throws Exception {
        StockEntity stock = new StockEntity("concurrency-product", "seller-1");
        stock.setAvailableQuantity(5);
        stockRepository.saveAndFlush(stock);

        ExecutorService executor = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new java.util.ArrayList<>();
        try {
            for (int i = 0; i < 10; i++) {
                String orderId = "order-" + i;
                futures.add(executor.submit(() -> {
                    start.await();
                    inventoryService.reserve(
                            UUID.randomUUID().toString(),
                            UUID.randomUUID(),
                            "OrderPlaced",
                            new OrderPlaced(
                                    orderId, "customer-1", new BigDecimal("10.00"),
                                    List.of(new OrderItem("concurrency-product", 1))));
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) future.get(30, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        StockEntity remaining = stockRepository.findByProductId("concurrency-product").orElseThrow();
        assertEquals(0, remaining.getAvailableQuantity());
        assertEquals(5L,
                reservationRepository.findAll().stream()
                        .filter(reservation -> "concurrency-product".equals(reservation.getProductId()))
                        .filter(reservation -> "RESERVED".equals(reservation.getStatus()))
                        .count());
    }

    @Test
    void productEventMarkerRollsBackWhenStockCreationFails() {
        String eventId = UUID.randomUUID().toString();
        assertThrows(RuntimeException.class, () -> inventoryService.createStock(eventId, "ProductCreated",
                new ProductCreated("rollback-product", null, "Name", BigDecimal.ONE)));
        assertFalse(processedEvents.existsById(eventId));
        assertFalse(stockRepository.findByProductId("rollback-product").isPresent());
    }

    @Test
    void concurrentReleaseEventsRestoreStockOnlyOnce() throws Exception {
        StockEntity stock = new StockEntity("release-product", "seller-1");
        stock.setAvailableQuantity(5);
        stockRepository.saveAndFlush(stock);
        inventoryService.reserve(UUID.randomUUID().toString(), UUID.randomUUID(), "OrderPlaced",
                new OrderPlaced("release-order", "customer-1", BigDecimal.ONE,
                        List.of(new OrderItem("release-product", 3))));

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<?> first = executor.submit(() -> {
                start.await();
                inventoryService.release(UUID.randomUUID().toString(), "PaymentFailed", "release-order",
                        "PAYMENT_FAILED", UUID.randomUUID());
                return null;
            });
            Future<?> second = executor.submit(() -> {
                start.await();
                inventoryService.release(UUID.randomUUID().toString(), "OrderCancelled", "release-order",
                        "ORDER_CANCELLED", UUID.randomUUID());
                return null;
            });
            start.countDown();
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
            assertEquals(5, stockRepository.findByProductId("release-product").orElseThrow().getAvailableQuantity());
            assertEquals(List.of("StockReserved", "StockReleased", "StockReleaseCompleted"),
                    db.queryForList("SELECT event_type FROM outbox_events WHERE aggregate_id=? "
                            + "ORDER BY aggregate_sequence", String.class, "release-order"));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void releaseBeforeOrderPlacementPreventsLateReservation() {
        StockEntity stock = new StockEntity("late-product", "seller-1");
        stock.setAvailableQuantity(5);
        stockRepository.saveAndFlush(stock);
        inventoryService.release(UUID.randomUUID().toString(), "StockReleaseRequested", "late-order",
                "ORDER_CANCELLED", UUID.randomUUID());
        inventoryService.reserve(UUID.randomUUID().toString(), UUID.randomUUID(), "OrderPlaced",
                new OrderPlaced("late-order", "customer-1", BigDecimal.ONE,
                        List.of(new OrderItem("late-product", 3))));
        assertEquals(5, stockRepository.findByProductId("late-product").orElseThrow().getAvailableQuantity());
        assertFalse(reservationRepository.findByOrderIdAndProductId("late-order", "late-product").isPresent());
    }
}

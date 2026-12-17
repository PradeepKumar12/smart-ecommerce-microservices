package com.smartecommerce.inventory.service;

import com.smartecommerce.contracts.events.OrderItem;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.inventory.InventoryApplication;
import com.smartecommerce.inventory.domain.ReservationRepository;
import com.smartecommerce.inventory.domain.StockEntity;
import com.smartecommerce.inventory.domain.StockRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(classes = InventoryApplication.class)
class InventoryConcurrencyTest {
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

    @Test
    void lastUnitsCannotBeOversold() throws Exception {
        StockEntity stock = new StockEntity("concurrency-product", "seller-1");
        stock.setAvailableQuantity(5);
        stockRepository.saveAndFlush(stock);

        ExecutorService executor = Executors.newFixedThreadPool(10);
        try {
            for (int i = 0; i < 10; i++) {
                String orderId = "order-" + i;
                Future<?> future = executor.submit(() -> inventoryService.reserve(
                        UUID.randomUUID().toString(),
                        UUID.randomUUID(),
                        "OrderPlaced",
                        new OrderPlaced(
                                orderId, "customer-1", new BigDecimal("10.00"),
                                List.of(new OrderItem("concurrency-product", 1)))));
                future.get();
            }
        } finally {
            executor.shutdown();
        }

        StockEntity remaining = stockRepository.findByProductId("concurrency-product").orElseThrow();
        assertEquals(0, remaining.getAvailableQuantity());
        assertEquals(5L,
                reservationRepository.findAll().stream()
                        .filter(reservation -> "concurrency-product".equals(reservation.getProductId()))
                        .filter(reservation -> "RESERVED".equals(reservation.getStatus()))
                        .count());
    }
}

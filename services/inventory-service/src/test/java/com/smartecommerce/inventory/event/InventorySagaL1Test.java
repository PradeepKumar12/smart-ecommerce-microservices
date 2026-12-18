package com.smartecommerce.inventory.event;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.OrderItem;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.ProductCreated;
import com.smartecommerce.contracts.events.StockReleaseRequested;
import com.smartecommerce.inventory.service.InventoryService;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(properties = {"saga.retry.interval-ms=100", "saga.retry.attempts=1"})
@Tag("Layer1")
class InventorySagaL1Test {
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

    @Autowired JdbcTemplate db;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired JsonMapper json;
    @Autowired InventoryService inventory;

    @Test
    void duplicateEventsAndReleaseBeforeOrderAreSafe() throws Exception {
        String product = UUID.randomUUID().toString();
        String order = UUID.randomUUID().toString();
        var productEvent = event(EventTypes.PRODUCT_CREATED,
                new ProductCreated(product, "seller", "Product", BigDecimal.ONE));
        send(TopicConstants.PRODUCTS_TOPIC, product, productEvent);
        send(TopicConstants.PRODUCTS_TOPIC, product, productEvent);
        await(() -> count("SELECT COUNT(*) FROM stock WHERE product_id=?", product) == 1);
        inventory.setStock("admin", "ROLE_ADMIN", product, 5);
        var release = event(EventTypes.STOCK_RELEASE_REQUESTED,
                new StockReleaseRequested(order, "ORDER_CANCELLED"));
        send(TopicConstants.PAYMENTS_TOPIC, order, release);
        await(() -> count("SELECT COUNT(*) FROM processed_events WHERE event_id=?",
                release.eventId().toString()) == 1);
        var placed = event(EventTypes.ORDER_PLACED,
                new OrderPlaced(order, "customer", BigDecimal.ONE, List.of(new OrderItem(product, 2))));
        send(TopicConstants.ORDERS_TOPIC, order, placed);
        send(TopicConstants.ORDERS_TOPIC, order, placed);
        await(() -> count("SELECT COUNT(*) FROM processed_events WHERE event_id=?",
                placed.eventId().toString()) == 1);
        assertEquals(0, count("SELECT COUNT(*) FROM reservation WHERE order_id=?", order));
        assertEquals(5, db.queryForObject("SELECT available_quantity FROM stock WHERE product_id=?",
                Integer.class, product));
    }

    @Test
    void badEventReachesDeadLetterAndDoesNotBlockNextEvent() throws Exception {
        String dlt = TopicConstants.PRODUCTS_TOPIC + ".inventory-service-dlt";
        try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(dlt, 1, (short) 1))).all().get(15, TimeUnit.SECONDS);
        }
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "inventory-dlt-test-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        String product = UUID.randomUUID().toString();
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(dlt));
            kafka.send(TopicConstants.PRODUCTS_TOPIC, product, "invalid-json").get(10, TimeUnit.SECONDS);
            send(TopicConstants.PRODUCTS_TOPIC, product, event(EventTypes.PRODUCT_CREATED,
                    new ProductCreated(product, "seller", "Product", BigDecimal.ONE)));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
            boolean found = false;
            while (System.nanoTime() < deadline && !found) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    if ("invalid-json".equals(record.value())) found = true;
                }
            }
            assertTrue(found, "Failed record must reach the dead-letter topic");
            await(() -> count("SELECT COUNT(*) FROM stock WHERE product_id=?", product) == 1);
        }
    }

    private int count(String sql, String id) {
        Integer value = db.queryForObject(sql, Integer.class, id);
        if (value == null) throw new IllegalStateException("Count unavailable");
        return value;
    }

    private void send(String topic, String key, Object payload) throws Exception {
        kafka.send(topic, key, json.writeValueAsString(payload)).get(10, TimeUnit.SECONDS);
    }

    private static <T> EventEnvelope<T> event(String type, T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), type, Instant.now(), UUID.randomUUID(), 1, payload);
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(100);
        }
        fail("Timed out waiting for inventory event");
    }
}

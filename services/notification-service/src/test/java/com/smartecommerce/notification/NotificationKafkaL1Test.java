package com.smartecommerce.notification;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.OrderStatusChanged;
import com.smartecommerce.contracts.events.PaymentRefunded;
import com.smartecommerce.contracts.events.PaymentSucceeded;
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

@SpringBootTest(properties = {"notification.retry.interval-ms=100", "notification.retry.attempts=1"})
@Testcontainers(disabledWithoutDocker = true)
@Tag("Layer1")
class NotificationKafkaL1Test {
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

    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired JdbcTemplate db;
    @Autowired JsonMapper json;

    @Test
    void consumesAndDeduplicatesOrderAndPaymentEvents() throws Exception {
        String order = UUID.randomUUID().toString();
        String customer = UUID.randomUUID().toString();
        var placed = envelope(EventTypes.ORDER_PLACED,
                new OrderPlaced(order, customer, new BigDecimal("10.00"), List.of()));
        send(TopicConstants.ORDERS_TOPIC, order, placed);
        send(TopicConstants.ORDERS_TOPIC, order, placed);
        await(() -> count(order) == 1);
        var paid = envelope(EventTypes.PAYMENT_SUCCEEDED,
                new PaymentSucceeded("payment", order, new BigDecimal("10.00")));
        var refund = envelope(EventTypes.PAYMENT_REFUNDED,
                new PaymentRefunded("payment", order, new BigDecimal("10.00"), "token=do-not-copy"));
        send(TopicConstants.PAYMENTS_TOPIC, order, paid);
        send(TopicConstants.PAYMENTS_TOPIC, order, refund);
        send(TopicConstants.PAYMENTS_TOPIC, order, refund);
        send(TopicConstants.ORDERS_TOPIC, order, envelope(EventTypes.ORDER_STATUS_CHANGED,
                new OrderStatusChanged(order, customer, "SHIPPED")));
        await(() -> count(order) == 4);
        assertEquals(4, db.queryForObject("SELECT COUNT(*) FROM notifications WHERE related_id=? AND recipient=?",
                Integer.class, order, customer));
        assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM notifications WHERE related_id=? AND body LIKE '%token%'",
                Integer.class, order));
    }

    @Test
    void failedMessageGoesToDeadLetterAndNextMessageIsProcessed() throws Exception {
        String dlt = TopicConstants.ORDERS_TOPIC + ".notification-dlt";
        try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", KAFKA.getBootstrapServers()))) {
            admin.createTopics(List.of(new NewTopic(dlt, 1, (short) 1))).all().get(15, TimeUnit.SECONDS);
        }
        Properties props = new Properties();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "notification-dlt-test-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        String order = UUID.randomUUID().toString();
        String customer = UUID.randomUUID().toString();
        var bad = envelope(EventTypes.ORDER_STATUS_CHANGED, new OrderStatusChanged(order, customer, "UNKNOWN"));
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(dlt));
            send(TopicConstants.ORDERS_TOPIC, order, bad);
            send(TopicConstants.ORDERS_TOPIC, order, envelope(EventTypes.ORDER_PLACED,
                    new OrderPlaced(order, customer, new BigDecimal("1.00"), List.of())));
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
            boolean found = false;
            while (System.nanoTime() < deadline && !found) {
                for (var record : consumer.poll(Duration.ofMillis(500))) {
                    if (record.value().contains(bad.eventId().toString())) found = true;
                }
            }
            assertTrue(found, "Failed event should reach the dead-letter topic");
            await(() -> count(order) == 1);
            assertEquals(0, db.queryForObject("SELECT COUNT(*) FROM processed_events WHERE event_id=?",
                    Integer.class, bad.eventId().toString()));
        }
    }

    private int count(String order) {
        Integer value = db.queryForObject("SELECT COUNT(*) FROM notifications WHERE related_id=?", Integer.class, order);
        return value == null ? 0 : value;
    }

    private void send(String topic, String key, Object event) throws Exception {
        kafka.send(topic, key, json.writeValueAsString(event)).get(10, TimeUnit.SECONDS);
    }

    private static <T> EventEnvelope<T> envelope(String type, T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), type, Instant.now(), UUID.randomUUID(), 1, payload);
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) return;
            Thread.sleep(100);
        }
        fail("Timed out waiting for notification");
    }
}

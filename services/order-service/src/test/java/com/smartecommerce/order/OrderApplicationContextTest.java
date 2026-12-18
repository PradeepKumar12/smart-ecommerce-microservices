package com.smartecommerce.order;

import com.smartecommerce.order.api.OrderController;
import com.smartecommerce.order.outbox.OutboxPublisher;
import com.smartecommerce.order.repository.OrderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(properties = {
        "spring.flyway.enabled=false",
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
                + "org.springframework.boot.data.jpa.autoconfigure.DataJpaRepositoriesAutoConfiguration",
        "spring.kafka.listener.auto-startup=false",
        "outbox.publish-delay-ms=3600000"
})
class OrderApplicationContextTest {
    @MockitoBean JdbcTemplate jdbc;
    @MockitoBean OutboxPublisher publisher;
    @MockitoBean OrderRepository repository;
    @Autowired OrderController controller;
    @Autowired KafkaTemplate<String, String> kafka;
    @Autowired KafkaListenerEndpointRegistry listeners;

    @Test
    void bootsWebAndKafkaComponents() {
        assertNotNull(controller);
        assertNotNull(kafka);
        assertNotNull(listeners);
    }
}

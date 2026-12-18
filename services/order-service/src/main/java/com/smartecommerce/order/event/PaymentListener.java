package com.smartecommerce.order.event;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.PaymentRefunded;
import com.smartecommerce.contracts.events.PaymentSucceeded;
import com.smartecommerce.contracts.events.StockReservationFailed;
import com.smartecommerce.contracts.events.StockReleaseCompleted;
import com.smartecommerce.order.service.OrderService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.beans.factory.annotation.Value;
import org.apache.kafka.common.TopicPartition;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.stereotype.Component;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PaymentListener {
    private final OrderService service;
    private final JsonMapper json;
    public PaymentListener(OrderService service, JsonMapper json) {
        this.service = service;
        this.json = json;
    }

    @KafkaListener(topics = TopicConstants.PAYMENTS_TOPIC, groupId = "order-service")
    public void receive(String message) {
        JsonNode node = json.readTree(message);
        if (node == null || !node.hasNonNull("eventType")) {
            throw new IllegalArgumentException("Missing event type");
        }
        String type = node.get("eventType").asString();
        if (EventTypes.PAYMENT_SUCCEEDED.equals(type)) {
            EventEnvelope<PaymentSucceeded> event = json.readValue(message, new TypeReference<>() {});
            service.paymentSucceeded(event);
        } else if (EventTypes.PAYMENT_REFUNDED.equals(type)) {
            EventEnvelope<PaymentRefunded> event = json.readValue(message, new TypeReference<>() {});
            service.paymentRefunded(event);
        }
    }

    @KafkaListener(topics = TopicConstants.INVENTORY_TOPIC, groupId = "order-service")
    public void receiveInventory(String message) {
        JsonNode node = json.readTree(message);
        if (node == null || !node.hasNonNull("eventType")) {
            throw new IllegalArgumentException("Missing event type");
        }
        if (EventTypes.STOCK_RESERVATION_FAILED.equals(node.get("eventType").asString())) {
            EventEnvelope<StockReservationFailed> event = json.readValue(message, new TypeReference<>() {});
            service.stockReservationFailed(event);
        } else if (EventTypes.STOCK_RELEASE_COMPLETED.equals(node.get("eventType").asString())) {
            EventEnvelope<StockReleaseCompleted> event = json.readValue(message, new TypeReference<>() {});
            service.stockReleaseCompleted(event);
        }
    }

    @Configuration
    static class RetryConfiguration {
        @Bean
        DefaultErrorHandler paymentErrorHandler(KafkaTemplate<String, String> kafka,
                @Value("${saga.retry.interval-ms:5000}") long interval,
                @Value("${saga.retry.attempts:3}") long attempts) {
            if (interval < 0 || attempts < 0) throw new IllegalArgumentException("Invalid saga retry settings");
            DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafka,
                    (record, exception) -> new TopicPartition(record.topic() + ".order-service-dlt", -1));
            recoverer.setFailIfSendResultIsError(true);
            DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(interval, attempts));
            handler.setClassifications(java.util.Map.of(Exception.class, true), true);
            return handler;
        }
    }
}

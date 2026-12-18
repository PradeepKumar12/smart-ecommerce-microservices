package com.smartecommerce.notification;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.OrderConfirmed;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.OrderStatusChanged;
import com.smartecommerce.contracts.events.PaymentRefunded;
import com.smartecommerce.contracts.events.PaymentSucceeded;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class NotificationListener {
    private final NotificationService service;
    private final JsonMapper json;

    public NotificationListener(NotificationService service, JsonMapper json) {
        this.service = service;
        this.json = json;
    }

    @KafkaListener(topics = TopicConstants.ORDERS_TOPIC, groupId = "notification-service")
    public void onOrder(String message) {
        switch (eventType(message)) {
            case EventTypes.ORDER_PLACED -> {
                EventEnvelope<OrderPlaced> event = json.readValue(message, new TypeReference<>() {});
                OrderPlaced payload = required(event.payload());
                service.process(event, payload.orderId(), required(payload.customerId()), null);
            }
            case EventTypes.ORDER_CONFIRMED -> {
                EventEnvelope<OrderConfirmed> event = json.readValue(message, new TypeReference<>() {});
                OrderConfirmed payload = required(event.payload());
                service.process(event, payload.orderId(), required(payload.customerId()), null);
            }
            case EventTypes.ORDER_CANCELLED -> {
                EventEnvelope<OrderCancelled> event = json.readValue(message, new TypeReference<>() {});
                service.process(event, required(event.payload()).orderId(), null, null);
            }
            case EventTypes.ORDER_STATUS_CHANGED -> {
                EventEnvelope<OrderStatusChanged> event = json.readValue(message, new TypeReference<>() {});
                OrderStatusChanged payload = required(event.payload());
                service.process(event, payload.orderId(), required(payload.customerId()), payload.status());
            }
            default -> { }
        }
    }

    @KafkaListener(topics = TopicConstants.PAYMENTS_TOPIC, groupId = "notification-service")
    public void onPayment(String message) {
        switch (eventType(message)) {
            case EventTypes.PAYMENT_SUCCEEDED -> {
                EventEnvelope<PaymentSucceeded> event = json.readValue(message, new TypeReference<>() {});
                service.process(event, required(event.payload()).orderId(), null, null);
            }
            case EventTypes.PAYMENT_REFUNDED -> {
                EventEnvelope<PaymentRefunded> event = json.readValue(message, new TypeReference<>() {});
                service.process(event, required(event.payload()).orderId(), null, null);
            }
            default -> { }
        }
    }

    private String eventType(String message) {
        JsonNode node = json.readTree(message);
        if (node == null || !node.hasNonNull("eventType") || !node.get("eventType").isString()) {
            throw new IllegalArgumentException("Missing event type");
        }
        return node.get("eventType").asString();
    }

    private static <T> T required(T payload) {
        if (payload == null) throw new IllegalArgumentException("Missing event payload");
        return payload;
    }
}

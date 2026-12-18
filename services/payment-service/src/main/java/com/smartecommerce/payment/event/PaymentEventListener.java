package com.smartecommerce.payment.event;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.TopicConstants;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.StockReserved;
import com.smartecommerce.payment.service.PaymentService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
public class PaymentEventListener {
    private final PaymentService service;
    private final JsonMapper json;

    public PaymentEventListener(PaymentService service, JsonMapper json) {
        this.service = service;
        this.json = json;
    }

    @KafkaListener(topics = TopicConstants.ORDERS_TOPIC, groupId = "payment-service")
    public void onOrderEvent(String message) {
        JsonNode node = json.readTree(message);
        if (node == null || !node.hasNonNull("eventType")) {
            throw new IllegalArgumentException("Missing event type");
        }
        if (EventTypes.ORDER_PLACED.equals(node.get("eventType").asString())) {
            EventEnvelope<OrderPlaced> event = json.readValue(message, new TypeReference<>() {});
            service.orderPlaced(event);
        } else if (EventTypes.ORDER_CANCELLED.equals(node.get("eventType").asString())) {
            EventEnvelope<OrderCancelled> event = json.readValue(message, new TypeReference<>() {});
            service.orderCancelled(event);
        }
    }

    @KafkaListener(topics = TopicConstants.INVENTORY_TOPIC, groupId = "payment-service")
    public void onInventoryEvent(String message) {
        JsonNode node = json.readTree(message);
        if (node == null || !node.hasNonNull("eventType")) {
            throw new IllegalArgumentException("Missing event type");
        }
        if (EventTypes.STOCK_RESERVED.equals(node.get("eventType").asString())) {
            EventEnvelope<StockReserved> event = json.readValue(message, new TypeReference<>() {});
            service.stockReserved(event);
        }
    }
}

package com.smartecommerce.inventory.event;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.PaymentFailed;
import com.smartecommerce.contracts.events.ProductCreated;
import com.smartecommerce.inventory.service.InventoryService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Component
public class InventoryEventListener {
    private final InventoryService inventoryService;
    private final JsonMapper jsonMapper;

    public InventoryEventListener(InventoryService inventoryService, JsonMapper jsonMapper) {
        this.inventoryService = inventoryService;
        this.jsonMapper = jsonMapper;
    }

    @KafkaListener(topics = "ecommerce.products", groupId = "inventory-service")
    public void onProductCreated(String message) {
        EventEnvelope<ProductCreated> event = jsonMapper.readValue(
                message, new TypeReference<>() {});
        if (EventTypes.PRODUCT_CREATED.equals(event.eventType())) {
            String eventId = event.eventId().toString();
            if (inventoryService.markProcessed(eventId, event.eventType())) {
                inventoryService.createStock(event.payload());
            }
        }
    }

    @KafkaListener(topics = "ecommerce.orders", groupId = "inventory-service")
    public void onOrderEvent(String message) {
        EventEnvelope<?> event = jsonMapper.readValue(
                message, new TypeReference<EventEnvelope<Object>>() {});
        if (EventTypes.ORDER_PLACED.equals(event.eventType())) {
            OrderPlaced payload = jsonMapper.convertValue(event.payload(), OrderPlaced.class);
            inventoryService.reserve(
                    event.eventId().toString(), event.correlationId(),
                    event.eventType(), payload);
            return;
        }
        if (EventTypes.ORDER_CANCELLED.equals(event.eventType())) {
            OrderCancelled payload = jsonMapper.convertValue(event.payload(), OrderCancelled.class);
            inventoryService.release(
                    event.eventId().toString(), event.eventType(),
                    payload.orderId(), "ORDER_CANCELLED", event.correlationId());
        }
    }

    @KafkaListener(topics = "ecommerce.payments", groupId = "inventory-service")
    public void onPaymentFailed(String message) {
        EventEnvelope<PaymentFailed> event = jsonMapper.readValue(
                message, new TypeReference<>() {});
        if (EventTypes.PAYMENT_FAILED.equals(event.eventType())) {
            PaymentFailed payload = event.payload();
            inventoryService.release(
                    event.eventId().toString(), event.eventType(),
                    payload.orderId(), "PAYMENT_FAILED", event.correlationId());
        }
    }
}

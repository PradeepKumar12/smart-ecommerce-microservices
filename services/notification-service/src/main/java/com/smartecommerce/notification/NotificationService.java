package com.smartecommerce.notification;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.notification.NotificationRepository.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Service
public class NotificationService {
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void process(EventEnvelope<?> event, String orderId, String customerId, String status) {
        if (event == null || event.eventId() == null || event.eventType() == null
                || event.occurredAt() == null || event.correlationId() == null || event.version() != 1
                || event.payload() == null) {
            throw new IllegalArgumentException("Invalid notification event envelope");
        }
        log.info("Processing notification event {} correlationId={}", event.eventType(), event.correlationId());
        identifier(orderId);
        if (customerId != null) identifier(customerId);
        Template template = template(event.eventType(), status);
        if (!repository.markEvent(event.eventId(), event.eventType())) return;
        if (customerId != null) repository.rememberRecipient(orderId, customerId);
        String recipient = customerId == null ? repository.recipient(orderId) : customerId;
        repository.save(event.eventId(), event.eventType(), recipient, template.subject(), template.body(), orderId);
    }

    @Transactional(readOnly = true)
    public Page list(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid pagination");
        return repository.list(page, size);
    }

    @Transactional(readOnly = true)
    public Page list(int page, int size, String type, String recipient) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid pagination");
        if (type != null && (type.isBlank() || type.length() > 100)) throw new IllegalArgumentException("Invalid type");
        if (recipient != null) identifier(recipient);
        return repository.list(page, size, type, recipient);
    }

    private static void identifier(String value) {
        if (value == null || value.isBlank() || value.length() > 36
                || !value.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("Invalid event identifier");
        }
    }

    private static Template template(String type, String status) {
        return switch (type) {
            case EventTypes.ORDER_PLACED -> new Template("Order received", "Your order has been received.");
            case EventTypes.ORDER_CONFIRMED -> new Template("Order confirmed", "Your order has been confirmed.");
            case EventTypes.ORDER_CANCELLED -> new Template("Order cancelled", "Your order has been cancelled.");
            case EventTypes.ORDER_STATUS_CHANGED -> switch (status == null ? "" : status) {
                case "SHIPPED" -> new Template("Order shipped", "Your order has been shipped.");
                case "DELIVERED" -> new Template("Order delivered", "Your order has been delivered.");
                default -> throw new IllegalArgumentException("Invalid order status");
            };
            case EventTypes.PAYMENT_SUCCEEDED -> new Template("Payment successful", "Your payment was successful.");
            case EventTypes.PAYMENT_REFUNDED -> new Template("Payment refunded", "Your payment has been refunded.");
            default -> throw new IllegalArgumentException("Unsupported notification event");
        };
    }

    private record Template(String subject, String body) {}
}

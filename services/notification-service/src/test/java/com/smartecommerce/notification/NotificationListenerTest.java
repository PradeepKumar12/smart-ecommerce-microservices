package com.smartecommerce.notification;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import com.smartecommerce.contracts.events.OrderCancelled;
import com.smartecommerce.contracts.events.OrderPlaced;
import com.smartecommerce.contracts.events.PaymentRefunded;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class NotificationListenerTest {
    @Test
    void dispatchesSupportedEventsAndIgnoresOthers() {
        NotificationService service = mock(NotificationService.class);
        JsonMapper json = JsonMapper.builder().build();
        NotificationListener listener = new NotificationListener(service, json);
        var placed = event(EventTypes.ORDER_PLACED,
                new OrderPlaced("order", "customer", new BigDecimal("1.00"), List.of()));
        var cancelled = event(EventTypes.ORDER_CANCELLED, new OrderCancelled("order", "reason"));
        var refunded = event(EventTypes.PAYMENT_REFUNDED,
                new PaymentRefunded("payment", "order", new BigDecimal("1.00"), "reason"));
        listener.onOrder(json.writeValueAsString(placed));
        listener.onOrder(json.writeValueAsString(cancelled));
        listener.onPayment(json.writeValueAsString(refunded));
        listener.onPayment(json.writeValueAsString(event(EventTypes.PAYMENT_FAILED, "ignored")));
        verify(service).process(placed, "order", "customer", null);
        verify(service).process(cancelled, "order", null, null);
        verify(service).process(refunded, "order", null, null);
        verifyNoMoreInteractions(service);
        assertThrows(IllegalArgumentException.class, () -> listener.onOrder("{}"));
    }

    private static <T> EventEnvelope<T> event(String type, T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), type, Instant.now(), UUID.randomUUID(), 1, payload);
    }
}

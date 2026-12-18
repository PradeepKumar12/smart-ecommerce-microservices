package com.smartecommerce.notification;

import com.smartecommerce.contracts.EventEnvelope;
import com.smartecommerce.contracts.EventTypes;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class NotificationServiceTest {
    private NotificationRepository repository;
    private NotificationService service;

    @BeforeEach
    void setup() {
        repository = mock(NotificationRepository.class);
        service = new NotificationService(repository);
    }

    @Test
    void duplicateIsNotSavedAndTemplatesNeverCopyEventPayload() {
        var event = event(EventTypes.ORDER_PLACED, "password=secret");
        when(repository.markEvent(event.eventId(), event.eventType())).thenReturn(true, false);
        service.process(event, "order", "customer", null);
        service.process(event, "order", "customer", null);
        verify(repository, times(1)).save(event.eventId(), event.eventType(), "customer",
                "Order received", "Your order has been received.", "order");
        verify(repository, times(1)).rememberRecipient("order", "customer");
    }

    @Test
    void paymentUsesPersistedOrderRecipient() {
        var event = event(EventTypes.PAYMENT_REFUNDED, "token=secret");
        when(repository.markEvent(event.eventId(), event.eventType())).thenReturn(true);
        when(repository.recipient("order")).thenReturn("customer");
        service.process(event, "order", null, null);
        verify(repository).save(event.eventId(), event.eventType(), "customer",
                "Payment refunded", "Your payment has been refunded.", "order");
    }

    @Test
    void invalidStatusAndInvalidPaginationAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.process(event(EventTypes.ORDER_STATUS_CHANGED, "payload"), "order", "customer", "OTHER"));
        assertThrows(IllegalArgumentException.class, () -> service.list(0, 101));
        verify(repository, never()).markEvent(any(), anyString());
    }

    private static EventEnvelope<String> event(String type, String payload) {
        return new EventEnvelope<>(UUID.randomUUID(), type, Instant.now(), UUID.randomUUID(), 1, payload);
    }
}

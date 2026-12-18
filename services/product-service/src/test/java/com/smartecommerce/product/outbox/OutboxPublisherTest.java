package com.smartecommerce.product.outbox;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {
    @Mock KafkaTemplate<String, String> kafka;
    @Test
    void failedPublicationRemainsPendingAndIsRetried() {
        OutboxRepository repository = mock(OutboxRepository.class);
        OutboxEntity event = new OutboxEntity("id", "event", "type", "topic", "payload");
        when(repository.findTop50ByStatusOrderByCreatedAtAsc("PENDING")).thenReturn(List.of(event));
        when(kafka.send("topic", "payload"))
                .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("unavailable")))
                .thenReturn(CompletableFuture.completedFuture(null));
        OutboxPublisher publisher = new OutboxPublisher(repository, kafka);
        publisher.publishPendingEvents();
        assertEquals("PENDING", event.getStatus());
        publisher.publishPendingEvents();
        assertEquals("PUBLISHED", event.getStatus());
        assertEquals(2, event.getAttempts());
    }
}

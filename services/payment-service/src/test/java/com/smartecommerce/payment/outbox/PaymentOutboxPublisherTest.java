package com.smartecommerce.payment.outbox;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.smartecommerce.payment.model.PaymentModels.PendingOutbox;
import com.smartecommerce.payment.repository.PaymentRepository;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

class PaymentOutboxPublisherTest {
    @Test
    void marksAnOutboxEventPublishedOnlyAfterKafkaAcknowledges() throws Exception {
        PaymentRepository repository = mock(PaymentRepository.class);
        @SuppressWarnings("unchecked")
        KafkaTemplate<String, String> kafka = mock(KafkaTemplate.class);
        PendingOutbox pending = new PendingOutbox("event-1", "order-1",
                "ecommerce.payments", "{\"eventType\":\"PaymentSucceeded\"}");
        when(repository.lockPendingOutbox(50)).thenReturn(List.of(pending));
        when(kafka.send(pending.topic(), pending.aggregateId(), pending.payload()))
                .thenReturn(CompletableFuture.completedFuture(null));

        new PaymentOutboxPublisher(repository, kafka, 1000).publish();

        verify(repository).markOutboxPublished("event-1");
    }
}

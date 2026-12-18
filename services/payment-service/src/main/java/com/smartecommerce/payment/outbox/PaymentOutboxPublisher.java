package com.smartecommerce.payment.outbox;

import com.smartecommerce.payment.repository.PaymentRepository;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "outbox.enabled", havingValue = "true", matchIfMissing = true)
public class PaymentOutboxPublisher {
    private final PaymentRepository repository;
    private final KafkaTemplate<String, String> kafka;
    private final long timeoutMillis;

    public PaymentOutboxPublisher(PaymentRepository repository, KafkaTemplate<String, String> kafka,
                                 @Value("${outbox.send-timeout-ms:5000}") long timeoutMillis) {
        if (timeoutMillis <= 0) throw new IllegalArgumentException("Invalid outbox timeout");
        this.repository = repository;
        this.kafka = kafka;
        this.timeoutMillis = timeoutMillis;
    }

    @Scheduled(fixedDelayString = "${outbox.publish-delay-ms:1000}")
    @Transactional
    public void publish() throws InterruptedException, ExecutionException, TimeoutException {
        List<com.smartecommerce.payment.model.PaymentModels.PendingOutbox> events =
                repository.lockPendingOutbox(50);
        for (var event : events) {
            try {
                kafka.send(event.topic(), event.aggregateId(), event.payload())
                        .get(timeoutMillis, TimeUnit.MILLISECONDS);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw exception;
            }
            repository.markOutboxPublished(event.eventId());
        }
    }
}

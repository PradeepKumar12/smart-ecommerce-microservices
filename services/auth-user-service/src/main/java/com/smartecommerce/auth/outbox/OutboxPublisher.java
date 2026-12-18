package com.smartecommerce.auth.outbox;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Component
public class OutboxPublisher {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public OutboxPublisher(OutboxRepository outboxRepository,
                           KafkaTemplate<String, String> kafkaTemplate) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Scheduled(fixedDelayString = "${outbox.publish-delay-ms:1000}")
    @Transactional
    public void publishPendingEvents() {
        List<OutboxEntity> pending =
                outboxRepository.findTop50ByStatusOrderByCreatedAtAsc("PENDING");
        for (OutboxEntity event : pending) {
            event.incrementAttempts();
            try {
                kafkaTemplate.send(event.getTopic(), event.getPayload()).get(5, TimeUnit.SECONDS);
                event.markPublished();
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Auth outbox publication interrupted", exception);
            } catch (ExecutionException | TimeoutException | org.apache.kafka.common.KafkaException exception) {
                log.warn("Auth outbox publication failed; will retry", exception);
                outboxRepository.save(event);
                return;
            }
            outboxRepository.save(event);
        }
    }
}

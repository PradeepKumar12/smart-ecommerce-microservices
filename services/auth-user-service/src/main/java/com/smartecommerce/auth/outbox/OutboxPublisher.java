package com.smartecommerce.auth.outbox;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class OutboxPublisher {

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
            kafkaTemplate.send(event.getTopic(), event.getPayload())
                    .whenComplete((result, error) -> {
                        if (error == null) {
                            event.markPublished();
                            outboxRepository.save(event);
                        } else {
                            outboxRepository.save(event);
                        }
                    });
        }
    }
}

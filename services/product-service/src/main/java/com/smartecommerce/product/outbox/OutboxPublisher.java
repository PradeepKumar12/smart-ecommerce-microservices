package com.smartecommerce.product.outbox;

import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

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
        for (OutboxEntity event :
                outboxRepository.findTop50ByStatusOrderByCreatedAtAsc("PENDING")) {
            event.incrementAttempts();
            kafkaTemplate.send(event.getTopic(), event.getPayload())
                    .whenComplete((result, error) -> {
                        if (error == null) {
                            event.markPublished();
                        }
                        outboxRepository.save(event);
                    });
        }
    }
}

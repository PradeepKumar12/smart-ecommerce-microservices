package com.smartecommerce.payment.event;

import java.util.Map;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class PaymentEventRetryConfiguration {
    @Bean
    DefaultErrorHandler paymentEventErrorHandler(KafkaTemplate<String, String> kafka,
            @Value("${saga.retry.interval-ms:5000}") long interval,
            @Value("${saga.retry.attempts:3}") long attempts) {
        if (interval < 0 || attempts < 0) throw new IllegalArgumentException("Invalid saga retry settings");
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafka,
                (record, exception) -> new TopicPartition(record.topic() + ".payment-service-dlt", -1));
        recoverer.setFailIfSendResultIsError(true);
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(interval, attempts));
        handler.setClassifications(Map.of(Exception.class, true), true);
        return handler;
    }
}

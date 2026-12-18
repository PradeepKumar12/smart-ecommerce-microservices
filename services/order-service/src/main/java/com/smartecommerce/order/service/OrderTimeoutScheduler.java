package com.smartecommerce.order.service;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "saga.timeout.enabled", havingValue = "true", matchIfMissing = true)
public class OrderTimeoutScheduler {
    private final OrderService orders;
    private final Duration timeout;

    public OrderTimeoutScheduler(OrderService orders, @Value("${saga.timeout.ms:900000}") long timeoutMillis) {
        if (timeoutMillis <= 0) throw new IllegalArgumentException("Order timeout must be positive");
        this.orders = orders;
        this.timeout = Duration.ofMillis(timeoutMillis);
    }

    @Scheduled(fixedDelayString = "${saga.timeout.poll-ms:30000}")
    public void cancelExpired() {
        orders.cancelExpired(timeout);
    }
}

package com.smartecommerce.payment.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class DeterministicPaymentSimulator {
    private final String failureKeyPrefix;

    public DeterministicPaymentSimulator(
            @Value("${payment.simulation.fail-key-prefix:fail-}") String failureKeyPrefix) {
        this.failureKeyPrefix = failureKeyPrefix;
    }

    public boolean shouldFail(String idempotencyKey) {
        return !failureKeyPrefix.isEmpty() && idempotencyKey.startsWith(failureKeyPrefix);
    }
}

package com.smartecommerce.payment.service;

public class PaymentException extends RuntimeException {
    public enum Kind { BAD_REQUEST, FORBIDDEN, NOT_FOUND, CONFLICT }

    private final Kind kind;

    public PaymentException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }
}

package com.smartecommerce.order.service;

public class OrderException extends RuntimeException {
    public enum Kind { NOT_FOUND, FORBIDDEN, CONFLICT }
    private final Kind kind;

    public OrderException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind kind() { return kind; }
}

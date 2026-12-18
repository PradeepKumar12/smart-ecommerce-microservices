package com.smartecommerce.order.product;

public class ProductLookupException extends RuntimeException {
    public enum Reason { NOT_FOUND, UNAVAILABLE, INVALID_RESPONSE }

    private final Reason reason;

    public ProductLookupException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public ProductLookupException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}

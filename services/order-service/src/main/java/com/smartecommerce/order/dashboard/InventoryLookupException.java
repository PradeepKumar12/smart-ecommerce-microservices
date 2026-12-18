package com.smartecommerce.order.dashboard;

public class InventoryLookupException extends RuntimeException {
    public InventoryLookupException(String message) {
        super(message);
    }

    public InventoryLookupException(String message, Throwable cause) {
        super(message, cause);
    }
}

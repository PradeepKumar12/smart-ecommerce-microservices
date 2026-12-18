package com.smartecommerce.contracts;

public final class EventTypes {

    public static final String USER_REGISTERED = "UserRegistered";
    public static final String ACCOUNT_STATUS_CHANGED = "AccountStatusChanged";
    public static final String PRODUCT_CREATED = "ProductCreated";
    public static final String STOCK_RESERVED = "StockReserved";
    public static final String STOCK_RESERVATION_FAILED = "StockReservationFailed";
    public static final String STOCK_RELEASED = "StockReleased";
    public static final String STOCK_RELEASE_REQUESTED = "StockReleaseRequested";
    public static final String STOCK_RELEASE_COMPLETED = "StockReleaseCompleted";
    public static final String ORDER_PLACED = "OrderPlaced";
    public static final String ORDER_CONFIRMED = "OrderConfirmed";
    public static final String ORDER_CANCELLED = "OrderCancelled";
    public static final String ORDER_STATUS_CHANGED = "OrderStatusChanged";
    public static final String PAYMENT_SUCCEEDED = "PaymentSucceeded";
    public static final String PAYMENT_FAILED = "PaymentFailed";
    public static final String PAYMENT_REFUNDED = "PaymentRefunded";

    private EventTypes() {
    }
}

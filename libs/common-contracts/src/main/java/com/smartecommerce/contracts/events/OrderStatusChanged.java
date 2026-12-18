package com.smartecommerce.contracts.events;

public record OrderStatusChanged(String orderId, String customerId, String status) {
}

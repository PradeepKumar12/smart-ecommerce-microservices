package com.smartecommerce.contracts.events;

public record AccountStatusChanged(String userId, String role, String status, long revision) {}

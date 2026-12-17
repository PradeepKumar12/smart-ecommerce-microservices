package com.smartecommerce.product.service;

public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) { super(message); }
}

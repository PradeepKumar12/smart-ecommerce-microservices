package com.smartecommerce.order.model;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class OrderModels {
    private OrderModels() {}

    public enum Status { PENDING, CONFIRMED, SHIPPED, DELIVERED, CANCELLED }

    public record CartItem(String productId, int quantity) {}
    public record Item(String productId, String productName, String sellerId,
                       BigDecimal unitPrice, int quantity, BigDecimal lineTotal) {}
    public record Order(String id, String customerId, Status status, BigDecimal totalAmount,
                        boolean paid, String paymentId, BigDecimal refundedAmount,
                        Instant createdAt, List<Item> items) {}
    public record SellerOrder(String id, Status status, Instant createdAt, List<Item> items) {}
    public record Page<T>(List<T> content, int page, int size, long totalElements, int totalPages) {}
    public record Sale(String orderId, Instant createdAt, long quantity,
                       BigDecimal gross, BigDecimal refunds) {}
    public record PeriodSales(String period, long soldQuantity, long totalOrders,
                              BigDecimal gross, BigDecimal refunds, BigDecimal netRevenue) {}
    public record Sales(long soldQuantity, long totalOrders, BigDecimal gross,
                        BigDecimal refunds, BigDecimal netRevenue,
                        List<PeriodSales> daily, List<PeriodSales> monthly) {}
}

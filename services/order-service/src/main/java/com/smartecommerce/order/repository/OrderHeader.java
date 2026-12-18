package com.smartecommerce.order.repository;

import com.smartecommerce.order.model.OrderModels.Order;
import com.smartecommerce.order.model.OrderModels.Status;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.hibernate.annotations.Immutable;

/** Read-only JPA view of the order header; mutations use locked JDBC statements. */
@Entity
@Immutable
@Table(name = "orders")
class OrderHeader {
    @Id
    private String id;
    @Column(name = "customer_id")
    private String customerId;
    @Enumerated(EnumType.STRING)
    private Status status;
    @Column(name = "total_amount")
    private BigDecimal totalAmount;
    private boolean paid;
    @Column(name = "payment_id")
    private String paymentId;
    @Column(name = "refunded_amount")
    private BigDecimal refundedAmount;
    @Column(name = "created_at")
    private Instant createdAt;

    protected OrderHeader() {}

    Order toOrder() {
        return new Order(id, customerId, status, totalAmount, paid, paymentId,
                refundedAmount, createdAt, List.of());
    }
}

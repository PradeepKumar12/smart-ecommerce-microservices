package com.smartecommerce.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reservation")
public class ReservationEntity {
    @Id @Column(length = 36) private String id;
    @Column(name = "order_id", nullable = false, length = 36) private String orderId;
    @Column(name = "product_id", nullable = false, length = 36) private String productId;
    @Column(nullable = false) private int quantity;
    @Column(nullable = false, length = 20) private String status;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected ReservationEntity() {}

    public ReservationEntity(String orderId, String productId, int quantity) {
        this.id = UUID.randomUUID().toString();
        this.orderId = orderId;
        this.productId = productId;
        this.quantity = quantity;
        this.status = "RESERVED";
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public String getOrderId() { return orderId; }
    public String getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public String getStatus() { return status; }
    public void release() {
        this.status = "RELEASED";
        this.updatedAt = Instant.now();
    }
}

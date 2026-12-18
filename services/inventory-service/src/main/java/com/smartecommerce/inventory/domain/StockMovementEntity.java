package com.smartecommerce.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stock_movement")
public class StockMovementEntity {
    @Id @Column(length = 36) private String id;
    @Column(name = "product_id", nullable = false, length = 36) private String productId;
    @Column(name = "movement_type", nullable = false, length = 30) private String movementType;
    @Column(name = "quantity_change", nullable = false) private int quantityChange;
    @Column(name = "reference_id", nullable = false, length = 36) private String referenceId;
    @Column(name = "created_at", nullable = false) private Instant createdAt;

    protected StockMovementEntity() {}

    public StockMovementEntity(String productId, String movementType, int quantityChange, String referenceId) {
        this.id = UUID.randomUUID().toString();
        this.productId = productId;
        this.movementType = movementType;
        this.quantityChange = quantityChange;
        this.referenceId = referenceId;
        this.createdAt = Instant.now();
    }
}

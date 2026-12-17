package com.smartecommerce.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "stock")
public class StockEntity {
    @Id @Column(length = 36) private String id;
    @Column(name = "product_id", nullable = false, length = 36) private String productId;
    @Column(name = "seller_id", nullable = false, length = 36) private String sellerId;
    @Column(name = "available_quantity", nullable = false) private int availableQuantity;
    @Version @Column(nullable = false) private long version;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "updated_at", nullable = false) private Instant updatedAt;

    protected StockEntity() {}

    public StockEntity(String productId, String sellerId) {
        this.id = UUID.randomUUID().toString();
        this.productId = productId;
        this.sellerId = sellerId;
        this.availableQuantity = 0;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public String getId() { return id; }
    public String getProductId() { return productId; }
    public String getSellerId() { return sellerId; }
    public int getAvailableQuantity() { return availableQuantity; }
    public long getVersion() { return version; }
    public void setAvailableQuantity(int quantity) {
        if (quantity < 0) throw new IllegalArgumentException("Available quantity cannot be negative");
        this.availableQuantity = quantity;
        this.updatedAt = Instant.now();
    }
    public void touch() { this.updatedAt = Instant.now(); }
}

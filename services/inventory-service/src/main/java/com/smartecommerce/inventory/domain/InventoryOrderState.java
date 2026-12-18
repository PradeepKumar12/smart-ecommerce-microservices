package com.smartecommerce.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "inventory_order_state")
public class InventoryOrderState {
    @Id
    @Column(name = "order_id", length = 36)
    private String orderId;

    @Column(name = "release_requested", nullable = false)
    private boolean releaseRequested;

    @Column(name = "outbox_sequence", nullable = false)
    private long outboxSequence;

    protected InventoryOrderState() {}

    public boolean isReleaseRequested() {
        return releaseRequested;
    }

    public void requestRelease() {
        releaseRequested = true;
    }

    public long nextSequence() {
        return ++outboxSequence;
    }
}

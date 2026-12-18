package com.smartecommerce.inventory.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "processed_events")
public class ProcessedEventEntity {
    @Id @Column(name = "event_id", length = 36) private String eventId;
    @Column(name = "event_type", nullable = false, length = 100) private String eventType;
    @Column(name = "processed_at", nullable = false) private Instant processedAt;

    protected ProcessedEventEntity() {}

    public ProcessedEventEntity(String eventId, String eventType) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.processedAt = Instant.now();
    }
}

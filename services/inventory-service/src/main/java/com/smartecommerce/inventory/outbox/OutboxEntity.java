package com.smartecommerce.inventory.outbox;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "outbox_events")
public class OutboxEntity {
    @Id @Column(length = 36) private String id;
    @Column(name = "event_id", nullable = false, length = 36) private String eventId;
    @Column(name = "event_type", nullable = false, length = 100) private String eventType;
    @Column(nullable = false, length = 100) private String topic;
    @Column(nullable = false, columnDefinition = "TEXT") private String payload;
    @Column(nullable = false, length = 20) private String status;
    @Column(nullable = false) private int attempts;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "published_at") private Instant publishedAt;
    @Column(name = "aggregate_id", length = 36) private String aggregateId;
    @Column(name = "aggregate_sequence") private Long aggregateSequence;

    protected OutboxEntity() {}

    public OutboxEntity(String id, String eventId, String eventType,
                        String topic, String payload, String aggregateId, long aggregateSequence) {
        this.id = id;
        this.eventId = eventId;
        this.eventType = eventType;
        this.topic = topic;
        this.payload = payload;
        this.status = "PENDING";
        this.attempts = 0;
        this.createdAt = Instant.now();
        this.aggregateId = aggregateId;
        this.aggregateSequence = aggregateSequence;
    }

    public String getTopic() { return topic; }
    public String getAggregateId() { return aggregateId; }
    public String getPayload() { return payload; }
    public String getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public void incrementAttempts() { attempts++; }
    public void markPublished() {
        status = "PUBLISHED";
        publishedAt = Instant.now();
    }
}

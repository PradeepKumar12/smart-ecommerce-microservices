package com.smartecommerce.order.outbox;

import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class OutboxPublisher {
    private record Pending(String id, String aggregate, String topic, String payload) {}
    private final JdbcTemplate db;
    private final KafkaTemplate<String, String> kafka;
    private final long timeoutMillis;

    public OutboxPublisher(JdbcTemplate db, KafkaTemplate<String, String> kafka,
                           @Value("${outbox.send-timeout-ms:5000}") long timeoutMillis) {
        if (timeoutMillis <= 0) throw new IllegalArgumentException("Invalid outbox timeout");
        this.db = db;
        this.kafka = kafka;
        this.timeoutMillis = timeoutMillis;
    }

    @Scheduled(fixedDelayString = "${outbox.publish-delay-ms:1000}")
    @Transactional
    public void publish() throws Exception {
        List<Pending> events = db.query("""
                SELECT e.event_id, e.aggregate_id, e.topic, e.payload FROM outbox_events e
                WHERE e.published_at IS NULL AND NOT EXISTS (
                    SELECT 1 FROM outbox_events earlier
                    WHERE earlier.aggregate_id=e.aggregate_id AND earlier.published_at IS NULL
                      AND earlier.aggregate_sequence<e.aggregate_sequence
                )
                ORDER BY e.created_at, e.event_id LIMIT 50 FOR UPDATE SKIP LOCKED
                """, (r, n) -> new Pending(r.getString(1), r.getString(2), r.getString(3), r.getString(4)));
        for (Pending event : events) {
            try {
                kafka.send(event.topic(), event.aggregate(), event.payload()).get(timeoutMillis, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Outbox publication interrupted", ex);
            } catch (java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ex) {
                throw new IllegalStateException("Outbox publication failed", ex);
            }
            db.update("UPDATE outbox_events SET published_at=UTC_TIMESTAMP(6) WHERE event_id=?", event.id());
        }
    }
}

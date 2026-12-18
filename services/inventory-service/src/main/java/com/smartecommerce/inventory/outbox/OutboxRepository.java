package com.smartecommerce.inventory.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface OutboxRepository extends JpaRepository<OutboxEntity, String> {
    @Query(value = """
            SELECT e.* FROM outbox_events e
            WHERE e.status = 'PENDING' AND (e.aggregate_id IS NULL OR NOT EXISTS (
                SELECT 1 FROM outbox_events earlier
                WHERE earlier.aggregate_id=e.aggregate_id AND earlier.status='PENDING'
                  AND earlier.aggregate_sequence<e.aggregate_sequence
            ))
            ORDER BY e.created_at,e.id LIMIT 50 FOR UPDATE SKIP LOCKED
            """, nativeQuery = true)
    List<OutboxEntity> lockPending();
}

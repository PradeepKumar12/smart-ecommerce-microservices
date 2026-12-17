package com.smartecommerce.inventory.outbox;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxRepository extends JpaRepository<OutboxEntity, String> {
    List<OutboxEntity> findTop50ByStatusOrderByCreatedAtAsc(String status);
}

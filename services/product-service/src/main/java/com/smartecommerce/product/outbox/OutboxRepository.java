package com.smartecommerce.product.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.util.List;

public interface OutboxRepository extends JpaRepository<OutboxEntity, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<OutboxEntity> findTop50ByStatusOrderByCreatedAtAsc(String status);
}

package com.smartecommerce.inventory.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<ReservationEntity, String> {
    Optional<ReservationEntity> findByOrderIdAndProductId(String orderId, String productId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<ReservationEntity> findByOrderIdAndStatus(String orderId, String status);
}

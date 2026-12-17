package com.smartecommerce.inventory.domain;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ReservationRepository extends JpaRepository<ReservationEntity, String> {
    Optional<ReservationEntity> findByOrderIdAndProductId(String orderId, String productId);
    List<ReservationEntity> findByOrderIdAndStatus(String orderId, String status);
}

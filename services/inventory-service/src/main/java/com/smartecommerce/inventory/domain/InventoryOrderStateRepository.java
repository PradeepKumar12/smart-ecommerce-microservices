package com.smartecommerce.inventory.domain;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InventoryOrderStateRepository extends JpaRepository<InventoryOrderState, String> {
    @Modifying
    @Query(value = "INSERT INTO inventory_order_state(order_id, release_requested) VALUES (:id, FALSE) "
            + "ON DUPLICATE KEY UPDATE order_id=order_id", nativeQuery = true)
    void ensureExists(@Param("id") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InventoryOrderState s where s.orderId = :id")
    Optional<InventoryOrderState> lockByOrderId(@Param("id") String orderId);
}

package com.smartecommerce.inventory.domain;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StockRepository extends JpaRepository<StockEntity, String>, JpaSpecificationExecutor<StockEntity> {
    Optional<StockEntity> findByProductId(String productId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from StockEntity s where s.productId = :productId")
    Optional<StockEntity> findByProductIdForUpdate(@Param("productId") String productId);

    List<StockEntity> findBySellerId(String sellerId);
    List<StockEntity> findAllByAvailableQuantityLessThanEqual(int threshold);

    @Modifying
    @Query("update StockEntity s set s.availableQuantity = s.availableQuantity + :quantity, s.updatedAt = :now, "
            + "s.version = s.version + 1 where s.productId = :productId")
    int addAvailableQuantity(@Param("productId") String productId,
                             @Param("quantity") int quantity,
                             @Param("now") java.time.Instant now);
}

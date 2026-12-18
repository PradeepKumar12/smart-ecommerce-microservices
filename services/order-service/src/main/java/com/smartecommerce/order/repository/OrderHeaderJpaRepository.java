package com.smartecommerce.order.repository;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface OrderHeaderJpaRepository extends JpaRepository<OrderHeader, String> {
    java.util.List<OrderHeader> findByCustomerIdOrderByCreatedAtDescIdDesc(String customerId, Pageable pageable);
    long countByCustomerId(String customerId);
}

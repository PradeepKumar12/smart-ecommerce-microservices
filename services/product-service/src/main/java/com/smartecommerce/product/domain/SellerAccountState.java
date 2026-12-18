package com.smartecommerce.product.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "seller_account_state")
public class SellerAccountState {
    @Id
    @Column(name = "seller_id", length = 36)
    private String sellerId;

    @Column(nullable = false, length = 20)
    private String status;

    @Column(nullable = false)
    private long revision;

    protected SellerAccountState() {}

    public String getStatus() {
        return status;
    }
}

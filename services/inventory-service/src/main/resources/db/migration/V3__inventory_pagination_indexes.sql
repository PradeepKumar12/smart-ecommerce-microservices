ALTER TABLE stock
    ADD INDEX idx_stock_seller_product (seller_id, product_id),
    ADD INDEX idx_stock_seller_quantity_product (seller_id, available_quantity, product_id);

ALTER TABLE orders
    ADD COLUMN saga_correlation_id CHAR(36) NULL,
    ADD INDEX idx_orders_pending_created (status, created_at);

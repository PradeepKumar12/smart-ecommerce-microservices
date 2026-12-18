CREATE TABLE inventory_order_state (
    order_id VARCHAR(36) NOT NULL PRIMARY KEY,
    release_requested BOOLEAN NOT NULL DEFAULT FALSE,
    outbox_sequence BIGINT NOT NULL DEFAULT 0
);

ALTER TABLE outbox_events
    ADD COLUMN aggregate_id VARCHAR(36) NULL,
    ADD COLUMN aggregate_sequence BIGINT NULL,
    ADD UNIQUE KEY uq_inventory_outbox_sequence (aggregate_id, aggregate_sequence),
    ADD INDEX idx_inventory_outbox_aggregate (aggregate_id, status, aggregate_sequence);

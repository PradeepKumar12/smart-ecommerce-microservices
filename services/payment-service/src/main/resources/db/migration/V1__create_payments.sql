CREATE TABLE payment_orders (
    order_id VARCHAR(36) NOT NULL,
    customer_id VARCHAR(36) NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    expected_items INT NOT NULL,
    stock_reserved BOOLEAN NOT NULL DEFAULT FALSE,
    cancelled BOOLEAN NOT NULL DEFAULT FALSE,
    correlation_id VARCHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (order_id),
    INDEX idx_payment_orders_customer_created (customer_id, created_at),
    CONSTRAINT chk_payment_order_amount CHECK (amount > 0),
    CONSTRAINT chk_payment_order_items CHECK (expected_items > 0)
);

CREATE TABLE payment_order_items (
    order_id VARCHAR(36) NOT NULL,
    product_id VARCHAR(36) NOT NULL,
    quantity INT NOT NULL,
    PRIMARY KEY (order_id, product_id),
    CONSTRAINT fk_payment_order_item_order FOREIGN KEY (order_id) REFERENCES payment_orders(order_id),
    CONSTRAINT chk_payment_order_item_quantity CHECK (quantity > 0)
);

CREATE TABLE stock_reservations (
    order_id VARCHAR(36) NOT NULL,
    product_id VARCHAR(36) NOT NULL,
    quantity INT NOT NULL,
    reserved_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (order_id, product_id),
    CONSTRAINT chk_payment_reservation_quantity CHECK (quantity > 0)
);

CREATE TABLE payments (
    id VARCHAR(36) NOT NULL,
    order_id VARCHAR(36) NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    status VARCHAR(20) NOT NULL,
    idempotency_key VARCHAR(255) NOT NULL,
    failure_reason VARCHAR(500) NULL,
    created_at TIMESTAMP(6) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_payments_order (order_id),
    UNIQUE KEY uq_payments_order_idempotency (order_id, idempotency_key),
    INDEX idx_payments_status_updated (status, updated_at),
    CONSTRAINT fk_payments_order FOREIGN KEY (order_id) REFERENCES payment_orders(order_id),
    CONSTRAINT chk_payment_amount CHECK (amount > 0),
    CONSTRAINT chk_payment_status CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED', 'REFUNDED'))
);

CREATE TABLE payment_idempotency (
    order_id VARCHAR(36) NOT NULL,
    idempotency_key VARCHAR(255) NOT NULL,
    operation VARCHAR(20) NOT NULL,
    payment_id VARCHAR(36) NOT NULL,
    response_payload TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (order_id, idempotency_key),
    INDEX idx_payment_idempotency_payment (payment_id),
    CONSTRAINT fk_payment_idempotency_payment FOREIGN KEY (payment_id) REFERENCES payments(id)
);

CREATE TABLE processed_events (
    event_id VARCHAR(36) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    processed_at TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (event_id)
);

CREATE TABLE outbox_events (
    id VARCHAR(36) NOT NULL,
    event_id VARCHAR(36) NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    topic VARCHAR(100) NOT NULL,
    aggregate_id VARCHAR(36) NOT NULL,
    aggregate_sequence BIGINT NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    published_at TIMESTAMP(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_payment_outbox_event (event_id),
    UNIQUE KEY uq_payment_outbox_sequence (aggregate_id, aggregate_sequence),
    INDEX idx_payment_outbox_pending (published_at, created_at)
);

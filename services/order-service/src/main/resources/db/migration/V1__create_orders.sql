CREATE TABLE carts (
    customer_id VARCHAR(36) PRIMARY KEY
);
CREATE TABLE cart_items (
    customer_id VARCHAR(36) NOT NULL,
    product_id VARCHAR(36) NOT NULL,
    quantity INT NOT NULL,
    PRIMARY KEY (customer_id, product_id),
    CONSTRAINT fk_cart_item_cart FOREIGN KEY (customer_id) REFERENCES carts(customer_id),
    CONSTRAINT chk_cart_quantity CHECK (quantity > 0)
);
CREATE TABLE orders (
    id VARCHAR(36) PRIMARY KEY,
    customer_id VARCHAR(36) NOT NULL,
    status VARCHAR(20) NOT NULL,
    total_amount DECIMAL(19,2) NOT NULL,
    paid BOOLEAN NOT NULL DEFAULT FALSE,
    payment_id VARCHAR(36) NULL,
    refunded_amount DECIMAL(19,2) NOT NULL DEFAULT 0,
    event_sequence BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP(6) NOT NULL,
    INDEX idx_orders_customer_created (customer_id, created_at),
    UNIQUE KEY uq_orders_payment (payment_id),
    CONSTRAINT chk_order_total CHECK (total_amount >= 0),
    CONSTRAINT chk_order_refunded CHECK (refunded_amount >= 0 AND refunded_amount <= total_amount)
);
CREATE TABLE order_items (
    id VARCHAR(36) PRIMARY KEY,
    order_id VARCHAR(36) NOT NULL,
    product_id VARCHAR(36) NOT NULL,
    product_name VARCHAR(255) NOT NULL,
    seller_id VARCHAR(36) NOT NULL,
    unit_price DECIMAL(19,2) NOT NULL,
    quantity INT NOT NULL,
    line_total DECIMAL(19,2) NOT NULL,
    INDEX idx_order_items_order (order_id),
    INDEX idx_order_items_seller_order (seller_id, order_id),
    CONSTRAINT fk_order_item_order FOREIGN KEY (order_id) REFERENCES orders(id),
    CONSTRAINT chk_item_quantity CHECK (quantity > 0),
    CONSTRAINT chk_item_price CHECK (unit_price >= 0 AND line_total >= 0)
);
CREATE TABLE processed_events (
    event_id VARCHAR(36) PRIMARY KEY,
    event_type VARCHAR(100) NOT NULL,
    processed_at TIMESTAMP(6) NOT NULL
);
CREATE TABLE seller_refunds (
    event_id VARCHAR(36) NOT NULL,
    order_id VARCHAR(36) NOT NULL,
    seller_id VARCHAR(36) NOT NULL,
    amount DECIMAL(19,2) NOT NULL,
    PRIMARY KEY (event_id, seller_id),
    INDEX idx_refunds_seller_order (seller_id, order_id),
    CONSTRAINT fk_refund_order FOREIGN KEY (order_id) REFERENCES orders(id),
    CONSTRAINT chk_refund_amount CHECK (amount >= 0)
);
CREATE TABLE outbox_events (
    event_id VARCHAR(36) PRIMARY KEY,
    aggregate_id VARCHAR(36) NOT NULL,
    aggregate_sequence BIGINT NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    topic VARCHAR(100) NOT NULL,
    payload TEXT NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    published_at TIMESTAMP(6) NULL,
    UNIQUE KEY uq_outbox_aggregate_sequence (aggregate_id, aggregate_sequence),
    INDEX idx_order_outbox_pending (published_at, created_at)
);

CREATE TABLE order_recipients (
    order_id VARCHAR(36) NOT NULL PRIMARY KEY,
    customer_id VARCHAR(36) NOT NULL
);
CREATE TABLE processed_events (
    event_id CHAR(36) NOT NULL PRIMARY KEY,
    event_type VARCHAR(100) NOT NULL,
    processed_at TIMESTAMP(6) NOT NULL
);
CREATE TABLE notifications (
    id CHAR(36) NOT NULL PRIMARY KEY,
    event_id CHAR(36) NOT NULL,
    type VARCHAR(100) NOT NULL,
    recipient VARCHAR(36) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    body TEXT NOT NULL,
    related_id VARCHAR(36) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    UNIQUE KEY uq_notification_event (event_id),
    INDEX idx_notification_created (created_at, id),
    INDEX idx_notification_recipient (recipient, created_at)
);

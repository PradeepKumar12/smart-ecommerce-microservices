CREATE TABLE seller_account_state (
    seller_id VARCHAR(36) NOT NULL PRIMARY KEY,
    status VARCHAR(20) NOT NULL,
    revision BIGINT NOT NULL
);

CREATE TABLE processed_user_events (
    event_id VARCHAR(36) NOT NULL PRIMARY KEY
);

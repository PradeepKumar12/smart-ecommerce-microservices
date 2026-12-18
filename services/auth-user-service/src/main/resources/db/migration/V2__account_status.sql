ALTER TABLE users
    ADD COLUMN account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN status_revision BIGINT NOT NULL DEFAULT 0,
    ADD INDEX idx_users_role_status (role, account_status);

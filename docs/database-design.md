# Database Design

Phase 1 provides infrastructure only. Service database schemas will be added
with each service phase. No cross-service database access or foreign keys are
used in the target architecture.

## Auth-User Service

The auth-user service owns the `auth_user_db` schema.

- `users`: account identity, BCrypt password hash, role and optional store name
- `outbox_events`: transactional `UserRegistered` event publication

The outbox status is `PENDING` or `PUBLISHED`; a published event is not retried.

## Product Service

The product service owns the `product_db` schema.

- `products`: seller ownership, name, description, `DECIMAL(19,2)` price and status
- `outbox_events`: transactional `ProductCreated` publication

Name and price columns have indexes for search. Stock is intentionally not
stored in this service.

## Inventory Service

The inventory service owns the `inventory_db` schema.

- `stock`: product and seller ownership, non-negative available quantity and optimistic version
- `reservation`: all reservations for an order and product; status is `RESERVED` or `RELEASED`
- `stock_movement`: adjustments, reservations and releases
- `processed_events`: idempotent Kafka event consumption
- `outbox_events`: transactional `StockReserved`, `StockReservationFailed` and `StockReleased` publication

Reservation updates use pessimistic locking and keep an order's stock changes
atomic. The service never joins or reads product, auth or order service tables.

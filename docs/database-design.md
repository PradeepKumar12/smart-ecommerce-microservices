# Database Design

Phase 1 provides infrastructure only. Service database schemas will be added
with each service phase. No cross-service database access or foreign keys are
used in the target architecture.

## Auth-User Service

The auth-user service owns the `auth_user_db` schema.

- `users`: account identity, BCrypt password hash, role, account status/revision and optional store name
- `outbox_events`: transactional `UserRegistered` and `AccountStatusChanged` event publication

The outbox status is `PENDING` or `PUBLISHED`; a published event is not retried.

## Product Service

The product service owns the `product_db` schema.

- `products`: seller ownership, name, description, `DECIMAL(19,2)` price and status
- `outbox_events`: transactional `ProductCreated` publication
- `seller_account_state`: latest observed seller account status and revision
- `processed_user_events`: idempotent account status event consumption

Name and price columns have indexes for search. Product visibility follows the
local seller account projection; older revisions cannot overwrite newer ones.
Stock is intentionally not stored in this service.

## Inventory Service

The inventory service owns the `inventory_db` schema.

- `stock`: product and seller ownership, non-negative available quantity and optimistic version
- `reservation`: all reservations for an order and product; status is `RESERVED` or `RELEASED`
- `stock_movement`: adjustments, reservations and releases
- `processed_events`: idempotent Kafka event consumption
- `outbox_events`: transactional `StockReserved`, `StockReservationFailed` and `StockReleased` publication

Reservation updates use pessimistic locking and keep an order's stock changes
atomic. The service never joins or reads product, auth or order service tables.
`inventory_order_state` serializes reservations and release intent per order,
preventing late reservations after release. Inventory outbox events created by
the saga use per-order sequences to preserve publication order.
`V3__inventory_pagination_indexes` adds seller/product and seller/quantity/
product indexes for the paged seller stock and low-stock queries.

## Order Service

The `order_db` schema is owned by the order service and is managed by its
Flyway migration. It contains `carts`, `cart_items`, `orders`, `order_items`,
`outbox_events`, `processed_events`, and `seller_refunds`. All money columns
are `DECIMAL(19,2)`. Order items retain product name, seller, quantity and
price snapshots. Foreign keys are service-local; indexes support customer
history, seller reporting and pending outbox lookup.

Cart writes and checkout lock the customer's cart row. The order, item rows,
outbox record and cart clearing commit together. Outbox records are keyed by
order and sequence; publication is at-least-once. Payment processing locks
the order and records the event ID in the same transaction as the update.

An order-level refund is split over original seller subtotals. Whole-cent
floor shares are calculated first; remaining cents go by descending fractional
remainder, with seller ID as the tie-breaker. A seller is capped at its
remaining unrefunded subtotal; any excess is redistributed in that same
deterministic order. Thus repeated partial refunds cannot over-refund a
seller, and all allocated cents sum to the event amount. Refunds exceeding
the remaining order balance are rejected. This allocation is a reporting
policy, not evidence that a specific seller's items were actually returned.

## Payment Service

The payment service owns `payment_db`. Its Flyway migration creates:

- `payment_orders` and `payment_order_items`: immutable owner, amount and
  expected-product snapshots obtained from `OrderPlaced`, plus cancellation
  state projected from `OrderCancelled`
- `stock_reservations`: distinct inventory confirmations, matched by product
  and quantity; payment is enabled only when every expected item is reserved
- `payments`: one current payment per order, with
  `PENDING`/`SUCCESS`/`FAILED`/`REFUNDED` status and the latest idempotency key
- `payment_idempotency`: unique `(order_id, idempotency_key)` response snapshots
  retained through retries/refunds
- `processed_events`: duplicate event guard for order/inventory Kafka inputs
- `outbox_events`: transactional version-1 payment event envelopes, ordered per
  order and published at least once

Payment operations lock the local order snapshot before checking ownership,
stock readiness, and payment state. The order's amount is `DECIMAL(19,2)`;
there are no cross-service foreign keys or database reads.
## Notification Service

`notification_db` is owned by notification-service. `order_recipients` maps
order IDs to customer IDs from order events; no cross-service database reads
occur. `processed_events` and `notifications` are written in one transaction
with a unique event ID so redelivery cannot create duplicate notifications.
The notification index supports newest-first admin pagination and recipient
lookups. Message bodies are fixed templates and do not copy event payloads.

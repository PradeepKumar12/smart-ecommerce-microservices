# Event Catalog

Every event is published inside `EventEnvelope<T>`:

```json
{
  "eventId": "11111111-1111-1111-1111-111111111111",
  "eventType": "OrderPlaced",
  "occurredAt": "2026-12-17T14:30:00Z",
  "correlationId": "22222222-2222-2222-2222-222222222222",
  "version": 1,
  "payload": {}
}
```

All events use JSON and use `BigDecimal` for monetary values. Additive fields
must be tolerated by consumers.

## Phase 3 Implementation

Customer and seller registration write `UserRegistered` into `outbox_events`
inside the same database transaction as the user record. A scheduled publisher
publishes the JSON envelope to `ecommerce.users` and marks the outbox record
as `PUBLISHED` after successful delivery.

## Phase 4 Implementation

Product creation writes `ProductCreated` into `outbox_events` in the same
transaction as the product row. The publisher sends the versioned envelope to
`ecommerce.products`; inventory-service will consume it in a later phase.

## Phase 5 Implementation

The inventory service consumes `ProductCreated`, `OrderPlaced`, `OrderCancelled`
and `PaymentFailed`. Duplicate events are ignored using `processed_events`.
Stock reservations are locked and committed atomically. Stock result events are
written to the inventory outbox and published to `ecommerce.inventory`.
`OrderPlaced` now includes an additive `items` array containing `productId` and
`quantity`.

## Phase 6 Implementation

The order service writes `OrderPlaced`, `OrderConfirmed` and `OrderCancelled`
to its transactional outbox and publishes to `ecommerce.orders`, keyed by
order ID. Publication is at-least-once; consumers must deduplicate event IDs.
The order service consumes version 1 `PaymentSucceeded` and `PaymentRefunded`
from `ecommerce.payments`, with processed IDs committed atomically with order
updates and refund allocations. A success must match the order total; a refund
must match the recorded payment and fit the remaining balance.

Payment producers key events by order ID and publish success before its
refunds. Failed event processing retries indefinitely and can block its Kafka
partition until the underlying issue is corrected. Payment-service outbox
sequence numbers preserve this order for a given order. Inventory/payment saga
coordination beyond gating payment on all `StockReserved` events is not
implemented in this phase.

| Event | Version | Topic | Producer | Consumers | Payload |
|---|---:|---|---|---|---|
| UserRegistered | 1 | ecommerce.users | auth-user-service | notification-service | userId, email, role |
| ProductCreated | 1 | ecommerce.products | product-service | inventory-service | productId, sellerId, name, price |
| StockReserved | 1 | ecommerce.inventory | inventory-service | order-service, payment-service | orderId, productId, quantity |
| StockReservationFailed | 1 | ecommerce.inventory | inventory-service | order-service | orderId, productId, requestedQuantity, reason |
| StockReleased | 1 | ecommerce.inventory | inventory-service | order-service | orderId, productId, quantity, reason |
| OrderPlaced | 1 | ecommerce.orders | order-service | inventory-service, payment-service, notification-service | orderId, customerId, totalAmount, items |
| OrderConfirmed | 1 | ecommerce.orders | order-service | notification-service | orderId, customerId |
| OrderCancelled | 1 | ecommerce.orders | order-service | inventory-service, payment-service, notification-service | orderId, reason |
| PaymentSucceeded | 1 | ecommerce.payments | payment-service | order-service, notification-service | paymentId, orderId, amount |
| PaymentFailed | 1 | ecommerce.payments | payment-service | inventory-service | paymentId, orderId, amount, reason |
| PaymentRefunded | 1 | ecommerce.payments | payment-service | order-service, notification-service | paymentId, orderId, amount, reason |
| OrderStatusChanged | 1 | ecommerce.orders | order-service | notification-service | orderId, customerId, status |

## Phase 8 Implementation

Notification-service consumes `OrderPlaced`, `OrderConfirmed`, `OrderCancelled`,
`OrderStatusChanged` (`SHIPPED`/`DELIVERED`), `PaymentSucceeded`, and
`PaymentRefunded`. The order service publishes the new `OrderStatusChanged`
event via its existing outbox; existing event payloads remain unchanged.
Recipients are customer IDs projected from order events. Fixed templates never
copy event payloads into message bodies; no email is sent.

Kafka retries a failed notification event three times at one-second intervals by
default (`NOTIFICATION_RETRY_ATTEMPTS` and `NOTIFICATION_RETRY_INTERVAL_MS`).
After retries, it is published to `<source-topic>.notification-dlt`; if that
publication fails the offset is not deliberately recovered. An order/payment
event arriving before its recipient projection can therefore reach the DLT:
restore the missing order projection and replay the original event, preserving
its event ID. The DLT contains original event data and must be access-controlled;
provision source and DLT topics and monitor their lag and failures.

## Phase 7 Implementation

The payment service stores `OrderPlaced` owner/amount snapshots, applies
`OrderCancelled`, and tracks matching `StockReserved` records before accepting
an initiation request. Cancelled orders cannot be charged. A payment's amount
is always copied from the order event. Payment writes,
idempotency response snapshots, and version-1 payment event envelopes commit
with the outbox row. A per-order database lock serializes retries, refunds and
duplicate requests. The configured local simulator deterministically fails
Idempotency-Key values with a configured prefix; no real processor is invoked.

## Example: PaymentSucceeded

```json
{
  "eventId": "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa",
  "eventType": "PaymentSucceeded",
  "occurredAt": "2026-12-17T14:32:00Z",
  "correlationId": "bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb",
  "version": 1,
  "payload": {
    "paymentId": "payment-100",
    "orderId": "order-100",
    "amount": "2499.95"
  }
}
```

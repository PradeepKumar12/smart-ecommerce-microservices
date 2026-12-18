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

The inventory service consumes `ProductCreated`, `OrderPlaced`, `PaymentFailed`
and `StockReleaseRequested`. Duplicate events are ignored using `processed_events`.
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
refunds. Payment-service outbox sequence numbers preserve this order for a
given order.

| Event | Version | Topic | Producer | Consumers | Payload |
|---|---:|---|---|---|---|
| UserRegistered | 1 | ecommerce.users | auth-user-service | — | userId, email, role |
| AccountStatusChanged | 1 | ecommerce.users | auth-user-service | product-service | userId, role, status, revision |
| ProductCreated | 1 | ecommerce.products | product-service | inventory-service | productId, sellerId, name, price |
| StockReserved | 1 | ecommerce.inventory | inventory-service | payment-service | orderId, productId, quantity |
| StockReservationFailed | 1 | ecommerce.inventory | inventory-service | order-service | orderId, productId, requestedQuantity, reason |
| StockReleased | 1 | ecommerce.inventory | inventory-service | — | orderId, productId, quantity, reason |
| StockReleaseRequested | 1 | ecommerce.payments | payment-service | inventory-service | orderId, reason |
| StockReleaseCompleted | 1 | ecommerce.inventory | inventory-service | order-service | orderId, reason |
| OrderPlaced | 1 | ecommerce.orders | order-service | inventory-service, payment-service, notification-service | orderId, customerId, totalAmount, items |
| OrderConfirmed | 1 | ecommerce.orders | order-service | notification-service | orderId, customerId |
| OrderCancelled | 1 | ecommerce.orders | order-service | payment-service, notification-service | orderId, reason |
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

## Phase 10 Implementation

Account changes commit with `AccountStatusChanged` in the auth outbox. Product
service consumes seller changes into a local projection, ignoring duplicate
events and older revisions. Inactive seller products are hidden without
changing their own product status; visibility is restored after an active
event. Projection updates are asynchronous: provision and monitor
`ecommerce.users.product-service-dlt` and consumer lag, and replay failures.
Customer account events are recorded but do not modify product visibility.

## Phase 9 Implementation

```mermaid
sequenceDiagram
    participant O as Order
    participant I as Inventory
    participant P as Payment
    O->>I: OrderPlaced
    alt Stock available
        I->>P: StockReserved (each item)
        Note over P: Customer initiates simulated payment
        alt Payment succeeds
            P->>O: PaymentSucceeded
            O->>O: Confirm order
        else Payment fails
            P->>I: PaymentFailed
            I->>O: StockReleaseCompleted
            O->>P: OrderCancelled
        end
    else Stock unavailable
        I->>O: StockReservationFailed
        O->>P: OrderCancelled
    end
    Note over O,P: Paid cancellation
    O->>P: OrderCancelled
    P->>O: PaymentRefunded
    P->>I: StockReleaseRequested
    I->>O: StockReleaseCompleted
```

The order service consumes `StockReservationFailed` and `StockReleaseCompleted`.
The payment service reacts to cancellation by refunding an existing successful
payment and then writing `StockReleaseRequested`; inventory no longer releases
directly on `OrderCancelled`. Payment failure also triggers a release. Inventory
records release intent under an order lock, so a late `OrderPlaced` cannot
reserve stock after release. Processed-event markers and state mutations share
transactions; delivery is at least once.

`saga.timeout.ms` (default 900000), `saga.timeout.poll-ms` (30000), and
`saga.timeout.enabled` configure pending-order expiry. New orders persist the
original correlation ID; old orders without one get a new ID at timeout.
`saga.retry.interval-ms` (5000) and `saga.retry.attempts` (3) configure
order, payment and inventory consumers. Failed records are sent to
`<source-topic>.<service>-dlt` (`order-service`, `payment-service`, or
`inventory-service`); unsuccessful DLT sends are retried rather than acknowledged.
Operators must provision and monitor the DLTs, fix the cause, and replay using
the original event ID. The DLT stores original payloads and needs access controls.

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

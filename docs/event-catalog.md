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

| Event | Version | Topic | Producer | Consumers | Payload |
|---|---:|---|---|---|---|
| UserRegistered | 1 | ecommerce.users | auth-user-service | notification-service | userId, email, role |
| ProductCreated | 1 | ecommerce.products | product-service | inventory-service | productId, sellerId, name, price |
| StockReserved | 1 | ecommerce.inventory | inventory-service | order-service, payment-service | orderId, productId, quantity |
| StockReservationFailed | 1 | ecommerce.inventory | inventory-service | order-service | orderId, productId, requestedQuantity, reason |
| StockReleased | 1 | ecommerce.inventory | inventory-service | order-service | orderId, productId, quantity, reason |
| OrderPlaced | 1 | ecommerce.orders | order-service | inventory-service, payment-service | orderId, customerId, totalAmount, items |
| OrderConfirmed | 1 | ecommerce.orders | order-service | notification-service | orderId, customerId |
| OrderCancelled | 1 | ecommerce.orders | order-service | inventory-service, payment-service, notification-service | orderId, reason |
| PaymentSucceeded | 1 | ecommerce.payments | payment-service | order-service, notification-service | paymentId, orderId, amount |
| PaymentFailed | 1 | ecommerce.payments | payment-service | order-service, notification-service | paymentId, orderId, amount, reason |
| PaymentRefunded | 1 | ecommerce.payments | payment-service | order-service, notification-service | paymentId, orderId, amount, reason |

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

# Payment Service SQL Practice

## Problem

Find payments that are still pending publication, oldest first, and show their
event type, order, and envelope.

## Query

```sql
SELECT event_type, aggregate_id AS order_id, payload, created_at
FROM outbox_events
WHERE published_at IS NULL
ORDER BY created_at, event_id;
```

## Explanation

The outbox stores the payment state change and event in one database
transaction. The publisher claims pending rows in order and marks them
published only after Kafka acknowledges delivery.

## Expected Output

Zero or more outbox rows, each containing one versioned payment event envelope
(`PaymentSucceeded`, `PaymentFailed`, or `PaymentRefunded`).

## Problem

Show each customer's current payment state and amount, newest orders first.

## Query

```sql
SELECT po.customer_id, p.order_id, p.amount, p.status, p.updated_at
FROM payments p
JOIN payment_orders po ON po.order_id = p.order_id
ORDER BY p.updated_at DESC, p.order_id;
```

## Explanation

The join is local to `payment_db`; it uses the payment service's event-derived
order snapshot and never crosses into another service's schema.

## Expected Output

One row per order that has a payment attempt, including the snapshot owner and
current status.

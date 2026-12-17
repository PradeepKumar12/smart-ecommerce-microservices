# PHASE-9: SAGA, OUTBOX AND IDEMPOTENT CONSUMERS

Harden the cross-service flow:

PlaceOrder -> StockReserved -> PaymentSucceeded -> OrderConfirmed
Failure paths: StockReservationFailed -> OrderCancelled, PaymentFailed -> StockReleased -> OrderCancelled, Cancel after payment -> Refund -> StockReleased

Implement:

- Outbox publisher (scheduled poller or CDC-free polling) in every publishing service with retry and publishedAt
- Processed-event table and idempotent handling in every consumer
- Retry with backoff and dead-letter topics
- correlationId propagated through HTTP and events, included in logs
- Timeouts: orders stuck in PENDING beyond a configured time are cancelled and stock released
- docs/event-catalog.md with a saga flow diagram (Mermaid)

Tests (Testcontainers MySQL and Kafka): full happy path, each failure path, duplicate and out-of-order events, crash between DB commit and publish (outbox recovers).

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Saga.

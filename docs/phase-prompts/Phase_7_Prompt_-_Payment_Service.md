# PHASE-7: PAYMENT SERVICE

Create `services/payment-service` (own schema). Simulated only. No real gateway.

Payment: id, orderId, amount (from the order event, never from the client), status (PENDING, SUCCESS, FAILED, REFUNDED), idempotencyKey, failureReason, timestamps.

Transitions: PENDING to SUCCESS or FAILED, FAILED to PENDING (retry), SUCCESS to REFUNDED. Nothing else.

Features:

- Initiate payment for own order after stock is reserved (consumes StockReserved or accepts API call with Idempotency-Key)
- Retry failed payment
- Refund (ROLE_ADMIN only, only SUCCESS payments)
- Deterministic simulation rule (configurable), not random
- Unique constraint (orderId, idempotencyKey). Same key returns the original result
- One SUCCESS payment per order
- Publishes PaymentSucceeded, PaymentFailed, PaymentRefunded (outbox)

Tests: happy, failed, retry, refund, duplicate key, concurrent duplicate requests, invalid transition, wrong owner.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Payment Service.

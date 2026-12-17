# PHASE-2: SHARED CONTRACTS AND COMMON LIBRARY

Create `libs/common-contracts` (plain Java 21 library, no Spring web dependencies).

Include:

- Event envelope: eventId, eventType, occurredAt, correlationId, version, payload
- Events: UserRegistered, ProductCreated, StockReserved, StockReservationFailed, StockReleased, OrderPlaced, OrderConfirmed, OrderCancelled, PaymentSucceeded, PaymentFailed, PaymentRefunded
- Common error response record (timestamp, status, error, message, path, correlationId)
- Role constants (ROLE_CUSTOMER, ROLE_SELLER, ROLE_ADMIN)
- Topic name constants

Rules:

- Money in events is a String or BigDecimal-safe representation, never double.
- Events are versioned. Document each in docs/event-catalog.md (producer, consumers, payload, example).

Add serialization tests (round trip, unknown field tolerance).

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Shared Contracts.

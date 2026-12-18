# Interview Questions and Model Answers

## Architecture and communication

1. **Why use database-per-service?** Each service owns and evolves its data independently; other services use APIs or events rather than cross-database reads.
2. **How does the transactional outbox avoid lost events?** The business change and outbox row commit together, while a publisher retries delivery and consumers tolerate duplicates.
3. **Why are Kafka consumers idempotent?** A processed-event record committed with the business update prevents redelivery from repeating an effect.
4. **How does checkout reserve inventory without a distributed transaction?** `OrderPlaced` starts a saga; inventory makes an atomic reservation and emits a result, and services compensate failures through later events.
5. **Why snapshot price and seller on an order item?** Product details can change after checkout, while payment and reporting need the purchase-time amount and seller.
6. **Why does the order service not charge during checkout?** Stock reservation is asynchronous; payment starts only after the order snapshot exists and expected items are reserved.

## Security and reliability

7. **Why does the gateway remove client-supplied identity headers?** It prevents callers from claiming another user's ID or role; the gateway derives trusted headers from a validated JWT.
8. **Why enforce authorization in services as well as the frontend?** UI checks are bypassable, so the backend remains the authoritative boundary for roles and ownership.
9. **How are payment retries made safe?** A unique idempotency key stores the original response, while a per-order lock serializes concurrent attempts and state transitions.
10. **How are refunds prevented from inflating seller earnings?** Refunds are allocated against each seller's remaining refundable subtotal; reports exclude cancelled/unpaid orders and subtract refunds.
11. **What does the login rate limiter protect, and what is its limitation?** It bounds attempts per client at the gateway; because it is process-local, scaled production needs a trusted edge limiter or shared store.
12. **How does the application avoid logging credentials?** The correlation filter writes only a canonical UUID to MDC; structured production logs include that field but not request bodies, passwords or authorization tokens.
13. **Why validate correlation IDs before logging?** A UUID-only value avoids arbitrary client content, oversized fields and log-injection characters while preserving a request identifier.

## Data and operations

14. **Why use `BigDecimal` and `DECIMAL(19,2)` for money?** Decimal arithmetic avoids binary floating-point representation errors in totals, refunds and persisted values.
15. **How does inventory prevent overselling?** It locks stock rows, checks available quantity and applies all order-item reservations atomically.
16. **Why paginate inventory and order lists in the database?** Pagination bounds transferred rows and memory use; supporting indexes avoid loading and filtering the full table.
17. **What is the difference between liveness and readiness?** Liveness determines whether a process should be restarted; readiness determines whether it should receive traffic.
18. **How do `dev`, `test` and `prod` profiles differ?** Development/test can expose Swagger UI; production requires external settings, uses structured logs and disables interactive API documentation.
19. **Why keep Actuator metrics off public ingress?** Diagnostics can reveal internal details; metrics should stay on internal networks, while probes use only needed health routes.
20. **What must pass before production readiness can be claimed?** Container-backed integration and Compose tests, deployment validation, a completed Java dependency scan and remediation of frontend development-tool audit findings.

## Frontend and testing

21. **Why do frontend role checks not replace backend authorization?** A user controls the browser and can call APIs directly, so the server must check every protected operation.
22. **Why reuse an idempotency key after a timeout?** The first request may have succeeded despite a lost response; reusing the key returns its original result instead of creating another payment.
23. **What do Testcontainers tests add beyond unit tests?** Real MySQL/Kafka tests cover migrations, transactions and message behavior that mocks cannot validate.
24. **Why is a gateway-level user journey also needed?** It verifies routing, JWT/role propagation and cross-service behavior beyond isolated service tests.

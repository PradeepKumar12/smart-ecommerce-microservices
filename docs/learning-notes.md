# Learning Notes

## Phase 17

- A servlet filter can put a validated request correlation ID into MDC for the
  lifetime of a request; always restore/clear thread-local state in `finally`.
- Spring Boot structured ECS logging serializes MDC fields and SLF4J key/value
  pairs, allowing machine-readable production logs without logging credentials
  or request bodies.
- Production profiles should override local defaults with required environment
  placeholders. Swagger UI and OpenAPI endpoints can remain available for
  development/testing while being disabled in production.
- Actuator liveness/readiness probes answer different questions from basic
  metrics; keep management routes internal and do not expose diagnostic detail.
- A green unit/build suite is not a production-readiness claim when container,
  database/Kafka integration, dependency audit or deployment checks remain
  unverified.

## Phase 16

- Public login throttling belongs at the gateway boundary; when a proxy is
  present, only trust forwarding data from a private peer and apply distributed
  limits at the edge when scaling gateway replicas.
- Credentialed CORS must use explicit origins; reject wildcard configuration
  before requests arrive.
- Pagination needs database-side filtering and matching indexes; filtering a
  seller's full stock list in Java grows memory and query cost with inventory.
- Lazy-loading role areas reduces the initial browser entry bundle, while
  database and load-test measurements still require a runtime environment.

## Phase 12

- Service-level Testcontainers tests validate databases and event consumers;
  a separate gateway journey is needed to verify the running services together.
- Host-run Kafka clients must receive a broker address resolvable from the host,
  not only the Docker Compose service DNS name.
- Integration suites using persistent local volumes should create unique
  fixtures and avoid deleting user data during cleanup.

## Phase 11

- Role-aware routes improve the interface but backend authorization remains authoritative.
- Checkout and payment are separate because stock reservation occurs asynchronously.
- Reusing an idempotency key protects payment retries after an uncertain response.
- Browser-exposed Vite variables are public; session storage is readable by
  same-origin scripts and does not replace XSS protection.

## Phase 10

- Seller order responses must filter order items by seller, not just orders.
- Platform reports count each paid, non-cancelled order once and subtract its
  allocated refunds without multiplying them by the number of items.
- Account-status projections use a monotonic revision to handle duplicate and
  out-of-order events. Gateway account checks fail closed if auth is unavailable.

## Phase 9

- Saga compensation writes refund and stock-release events to the same payment
  transaction and preserves their per-order publication order.
- A durable inventory release marker prevents delayed reservation events from
  reserving stock after cancellation.
- A processed-event marker must commit with its business operation, not before.

## Phase 1

- A Maven parent POM centralizes Java and Spring dependency versions.
- Child modules inherit build configuration from the parent.
- Spring Boot Actuator exposes operational health endpoints.
- Docker Compose named volumes preserve MySQL and Kafka data across restarts.
- Kafka KRaft mode removes the separate ZooKeeper dependency.

## Phase 2

- Event envelopes separate transport metadata from domain payloads.
- Versioned event names prevent consumers from misreading contract changes.
- `BigDecimal` is safer than `double` or `float` for monetary event values.
- Unknown JSON fields should be tolerated to support backward-compatible rollout.

## Phase 3

- JWT secrets must be validated during startup before a service accepts traffic.
- Gateway header filtering prevents clients from spoofing service identity.
- BCrypt protects password hashes while login remains generic for wrong credentials.
- The outbox stores event publication in the same transaction as the user change.
- Spring Cloud 2025.1.2 is compatible with Spring Boot 4.1.x.

## Phase 4

- Seller ownership is derived only from the gateway's trusted `X-User-*` headers.
- Cross-seller mutations return 404 rather than revealing another seller's product.
- Public sorting is whitelisted and paginated search never exposes disabled products.
- Product prices use `BigDecimal` and `DECIMAL(19,2)`.
- The product service publishes `ProductCreated` through its own outbox.

## Phase 5

- Pessimistic stock locks serialize competing reservations for the last units.
- A reservation is all-or-nothing for an order; a failed item produces no partial stock change.
- `processed_events` prevents duplicate Kafka events from reserving or releasing stock twice.
- Stock adjustments and movement history are recorded by the inventory service only.
- Low-stock thresholds are configuration values and are not stored per seller.

## Phase 6

Checkout must obtain the current active product price and seller from the
product service, rather than accepting either value from the cart request.
The quote client applies connection and request timeouts and parses prices as
`BigDecimal`. Checkout records price and seller snapshots together with an
outbox entry, in the same transaction that clears the cart. Payment event IDs
are stored transactionally to prevent duplicate sales/refunds. A proportional
cent allocation has deterministic remainders and seller refund caps.

## Phase 7

- Payment amounts and customer ownership come from the durable `OrderPlaced`
  event projection, never from a payment request body.
- `StockReserved` can contain one event per product, so the service tracks
  unique order/product pairs and waits until every order item is reserved.
- The order cancellation projection prevents a delayed payment request from
  charging an order already cancelled in the order service.
- A row lock on the local order snapshot serializes concurrent idempotent
  requests and retry/refund state transitions.
- A separate idempotency ledger preserves the original response even as a
  failed payment is retried using a different key.
- The database update, idempotency response, and payment outbox event commit
  atomically; Kafka delivery is retried and may be at least once.
- A prefix-based deterministic simulator makes success/failure paths testable
  without network calls, real payment credentials, or external services.
## Notification consumer

The notification service records a processed event ID and a fixed-template
notification in the same transaction. An order-to-customer projection avoids
cross-service database access. A bounded retry and dead-letter topic isolate
notification failures from producers; dead-letter messages require monitoring
and controlled replay after the cause has been fixed.

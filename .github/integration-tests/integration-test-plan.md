# Phase 12 Integration Test Plan

## Scope and strategy

Use Layer 1 local tests with real MySQL and Kafka containers for service-level
database, consumer, outbox, idempotency, and concurrency behavior. Add a gateway
journey against the project's Compose MySQL/Kafka and all seven packaged Spring
Boot applications. The gateway journey uses unique test identities and
products; it does not truncate databases or delete Compose volumes.

The test runner executes tagged Maven integration tests, then starts the local
Compose dependencies and packaged services on dynamically allocated loopback
ports. Application access is only through the gateway, except actuator health
probes used to wait for startup. A test-only JWT signing secret and seeded
admin credentials are generated/configured by the runner; no production
credentials or external providers are used.

## Existing coverage and gaps

| Component | Existing real-resource coverage | Phase 12 additions |
|---|---|---|
| Auth-user | MySQL registration, duplicate email, login, account status/outbox | Layer 1 tag; gateway customer/seller/admin journey and expired-token check |
| Product | MySQL repositories and seller status projection | Layer 1 tag; gateway seller create and cross-seller denial |
| Inventory | MySQL concurrent reservations and Kafka event deduplication, DLT and release-before-reservation | Layer 1 tags; gateway last-unit concurrent checkout and saga release |
| Orders | MySQL/Kafka outbox, event handling, refunds, seller reports, checkout race | Layer 1 tag; gateway checkout, payment confirmation, cancellation and service-outage journey |
| Payments | MySQL idempotency, refund, retry, ownership and concurrent payment | Layer 1 tag; gateway payment-ledger reconciliation and duplicate idempotency request |
| Notifications | MySQL/Kafka event storage, deduplication and DLT | Layer 1 tag; gateway confirms notification persistence and recovery after consumer outage |
| API Gateway | Unit/context tests for JWT, account status, header stripping and route authorization | Cross-service gateway access matrix, expired JWT and request-flow coverage |

Before this phase, the service tests used Testcontainers but lacked a common
`Layer1` tag and `L1Test` class suffix. There was no repeatable test that drove
the complete running service stack through the gateway.

## Components and scenarios

1. Register and log in customers and sellers; authenticate the seeded admin.
2. Seller creates a product and sets stock; a customer adds it to cart and
   checks out.
3. Inventory reservation enables simulated payment; payment success confirms
   the order and asynchronous notification storage is observed.
4. Compare the order amount, payment ledger amount and seller gross/net report.
5. Replay a payment and a refund with the same idempotency key; ensure seller
   refund allocation is applied once.
6. Cancel the refunded order and verify stock is released. Trigger a
   deterministic simulated payment failure and verify the saga cancels and
   releases stock.
7. Race two checkouts for a one-unit product; exactly one remains pending and
   the other is cancelled for insufficient stock.
8. Stop notification-service during checkout, verify order processing
   continues, restart the consumer and verify its queued notification arrives.
9. Verify empty-cart and invalid-transition conflicts, expired JWT rejection,
   customer/seller/admin route restrictions, and seller ownership concealment.
10. Existing tagged Kafka tests replay duplicate domain events and verify
    processed-event deduplication. Existing Testcontainers concurrency tests
    race reservations and payments against real MySQL.

## Dependencies and setup

- Java 21 and the checked-in Maven wrapper.
- Node.js 24+ for the dependency-free gateway journey script.
- Docker Engine or another Docker-compatible Testcontainers runtime.
- The Compose MySQL and Kafka services. Compose's named volumes are preserved;
  the runner never runs `docker compose down -v`.
- All backend modules are packaged by `mvn clean verify` before the gateway
  journey starts them as local Java processes.
- Kafka advertises `localhost:9092` for these host-run services. Containerized
  application networking is outside this phase.

## Commands

From the repository root:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .github\integration-tests\run-layer1-tests.ps1
```

```bash
bash .github/integration-tests/run-layer1-tests.sh
```

The runner checks Docker, runs `mvn clean verify -Dgroups=Layer1`, then runs
`node scripts/phase-12-e2e.mjs`. Service logs are written under
`.github/integration-tests/logs/` and are not committed.

## Validation criteria

- Each service's Flyway migrations complete against its own Compose MySQL
  schema; each Kafka consumer/outbox connects to the Compose broker.
- Gateway flow assertions use actual HTTP status codes and returned records.
- Successful and failed payment outcomes drive their respective order and
  inventory saga outcomes.
- Sales totals reconcile with the payment; duplicate refund operations do not
  double-count refunds.
- One-unit concurrent purchase leaves exactly one reservation.
- Notification-service absence does not block checkout and its consumer
  processes the queued message after restart.
- The Maven test report discovers tagged Layer 1 tests; runner emits a single
  explicit pass/fail result.

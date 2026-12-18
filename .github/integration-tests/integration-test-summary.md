# Phase 12 Integration Test Summary

## Tests and harness added

- `services/auth-user-service/src/test/java/com/smartecommerce/auth/AuthServiceL1Test.java`
  — real MySQL registration, login and account-status/outbox behavior.
- `services/product-service/src/test/java/com/smartecommerce/product/domain/ProductRepositoryL1Test.java`
  — real MySQL product repository and seller account projection.
- `services/inventory-service/src/test/java/com/smartecommerce/inventory/service/InventoryConcurrencyL1Test.java`
  — real MySQL concurrent last-stock reservation and release behavior.
- `services/inventory-service/src/test/java/com/smartecommerce/inventory/event/InventorySagaL1Test.java`
  — real Kafka/MySQL inventory event deduplication, release ordering and DLT.
- `services/order-service/src/test/java/com/smartecommerce/order/OrderInfrastructureL1Test.java`
  — real Kafka/MySQL order outbox, payment/refund events, seller reports and
  checkout concurrency.
- `services/payment-service/src/test/java/com/smartecommerce/payment/PaymentMySqlL1Test.java`
  — real MySQL payment idempotency, retry, refund, ownership and concurrency.
- `services/notification-service/src/test/java/com/smartecommerce/notification/NotificationKafkaL1Test.java`
  — real Kafka/MySQL notification deduplication and DLT processing.
- `scripts/phase-12-e2e.mjs` — local, packaged-service journey through the API
  Gateway covering the phase prompt scenarios.
- `.github/integration-tests/run-layer1-tests.ps1` and
  `.github/integration-tests/run-layer1-tests.sh` — Docker preflight, tagged
  Maven suite and gateway journey.

The Testcontainers classes are named with the `L1Test` suffix and tagged
`Layer1` for filtered execution. No production service code was changed. The
Compose Kafka advertised endpoint was corrected for host-run services.

## Coverage improvement

Adds a repeatable, full HTTP journey through the gateway and names/tagging for
the service-level real MySQL/Kafka tests. The journey checks customer/seller/
admin access, product ownership, checkout, payment success and failure,
notification persistence/recovery, sales/payment reconciliation, idempotent
refunds, stock release and the last-unit race.

## Execution results

**Maven verify: passed.** 118 tests discovered, 90 passed, 28 skipped, 0
failed. The skipped tests are MySQL/Kafka Testcontainers or isolated local
MySQL tests. A targeted `-Dgroups=Layer1` run discovered the tagged auth tests
(3 skipped because no Docker environment was available), confirming the tag
filter and runner class naming.

The current machine has Java 21 and Node.js, but Docker and Podman are
unavailable. The Compose-based gateway journey was not run; the runner exits
at its Docker prerequisite check. `node --check scripts/phase-12-e2e.mjs`
passed. No live MySQL, Kafka, gateway, or cross-service result is claimed.

`git diff --check` passed. The completed frontend was not changed in this
phase; its previous build/test results remain separate.

## Re-run

- Windows: `powershell.exe -NoProfile -ExecutionPolicy Bypass -File .github/integration-tests/run-layer1-tests.ps1`
- Bash: `bash .github/integration-tests/run-layer1-tests.sh`
- Gateway journey only, after building and starting its Docker dependencies:
  `node scripts/phase-12-e2e.mjs`

Runtime service logs are written under `.github/integration-tests/logs/`.

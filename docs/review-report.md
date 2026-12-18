# Phase 17 Final Review

## Verdict

**NOT PRODUCTION READY.** The source/build checks passed, but the
container-backed integration, Compose, Kubernetes and full Java dependency
scan checks remain unverified. The frontend development/test dependency audit
still reports two critical and five moderate advisories. No deployment was
performed.

## Review scope and changes made

The final review covered the service map and event flows, security boundaries,
Java/TypeScript build and test output, Flyway SQL, measured coverage and
deployment/documentation status.

Changes made for the Phase 17 requirements:

- Added the shared servlet observability library. It canonicalizes or creates
  UUID correlation IDs, places them in MDC for request-scoped logs, propagates
  the value to downstream code and responses, and clears/restores MDC in
  `finally`. Gateway production-profile smoke testing confirmed an ECS JSON
  rejection log with a top-level correlation ID; the gateway also canonicalizes
  incoming IDs and returns them in a response header.
- Added Springdoc OpenAPI 3.1.1 to all seven Java services, named
  `bearerAuth` schemes and endpoint security annotations. Public auth/product
  read endpoints remain documented as public. OpenAPI and Swagger UI are
  enabled only for `dev`/`test` and disabled for `prod`.
- Added `health,metrics` exposure, health probe configuration and explicit
  `dev`, `test` and `prod` profile documents. Production placeholders require
  database/Kafka credentials, JWT secret, CORS origins and downstream service
  URLs where relevant. Local Compose and Kubernetes configuration selects
  `dev`.
- Updated architecture, API, deployment, learning, interview and readiness
  documentation. No schema or event contract changed.

## Findings

### Architecture

- Database-per-service boundaries and event-driven sagas are documented.
  Services communicate through their own APIs, Kafka and local projections;
  no cross-service database reads or foreign keys were found.
- Order checkout snapshots the purchase-time price/seller, and the payment,
  inventory and notification services use their event-owned data.
- The Compose and Kubernetes examples are local demos. They use single-node
  data stores and, in Kubernetes, shared MySQL root credentials; they are not
  production topologies.

### Security

- The gateway validates JWTs, strips client identity headers, enforces roles,
  applies login throttling and adds security headers. Services retain backend
  ownership and role checks.
- Correlation values are UUID-validated before forwarding/logging; no
  credentials, request bodies or authorization tokens are added to the new
  log fields.
- The in-memory login limiter is process-local, and therefore insufficient as
  the only control for a horizontally scaled public endpoint.
- OpenAPI is available only in development/test and disabled in production.
  Actuator metrics must remain off public ingress.
- The previous Phase 16 security review is in
  [security-review.md](security-review.md); its deployment caveats still apply.

### SQL and data integrity

- Reviewed Flyway migrations use `DECIMAL(19,2)` for money and include
  service-local keys/indexes for user, product, inventory, order, payment,
  notification and outbox lookups.
- No sample/demo seed inserts or cross-service foreign keys were found.
- Query-plan and live migration behavior remain unverified without MySQL.

### Quality, tests and coverage

- `.\mvnw.cmd clean verify` passed: 102 tests passed, 28 Docker-dependent
  tests skipped, 0 failures/errors.
- Gateway smoke checks passed in `dev` and `prod`: OpenAPI/bearer scheme and
  readiness returned successfully in `dev`; `prod` failed fast without the
  required JWT secret, disabled OpenAPI (404) with local test values, and
  returned 401 plus a matching response/log correlation ID for an anonymous
  business request.
- Frontend build, lint and coverage tests passed: 12 tests.
- JaCoCo measured 58.76% line and 44.60% branch coverage across nine modules;
  frontend coverage was 52.85% lines/statements, 69.86% branches and 40.36%
  functions.
- The full npm audit reports 7 development/test dependency advisories (2
  critical, 5 moderate); production-only audit reports 0. No breaking
  toolchain upgrade was made.
- The Java dependency scan is incomplete because OWASP Dependency-Check could
  not finish the NVD update. Maven also emitted Byte Buddy dynamic-agent
  runtime warnings and Spring Cloud Gateway route validation deprecation
  warnings.

## Prioritized follow-up

| Priority | Improvement | Reason |
|---|---|---|
| P1 | Upgrade the Vitest/coverage dependency tree and rerun both npm audits | The current test-tool dependency tree has 2 critical and 5 moderate advisories; the available fix is a breaking major upgrade. |
| P1 | Run all 28 skipped container-backed tests and the Compose smoke test | MySQL/Kafka integration, concurrency and full user journeys have not run in this environment. |
| P1 | Complete OWASP Dependency-Check with a working NVD feed and address findings | No complete Java dependency report is available. |
| P1 | Validate and smoke-test Kubernetes manifests on kind/minikube | No manifest or cluster run was possible here; manifests are local demo examples only. |
| P2 | Move public login throttling to a trusted shared edge/store before scaling | The current limiter is process-local and resets on restart. |
| P2 | Add production-specific database accounts, backups/restore, TLS, alerting and network policy | Current deployment manifests intentionally use local/demo assumptions. |
| P2 | Raise and enforce service/frontend coverage thresholds | Current measured line coverage is below 60% in both aggregate reports, and several service branches remain uncovered. |

## Paid-options check

`docs/paid-options.md` was reviewed and remains complete for the currently
documented managed services. It records free local equivalents and directs the
user to verify current pricing. No cloud account, paid API, payment provider or
email provider was used.

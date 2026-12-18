# Phase 17 Final Review

## Verdict

**NOT PRODUCTION READY.** Maven and frontend checks passed, but container-backed
integration, Compose, Kubernetes and complete Java dependency-scan checks remain
unverified. The frontend dependency audit is now clean. No production
deployment was performed.

## Review scope and changes made

The review covered the service map and event flows, security boundaries,
Java/TypeScript build and test output, Flyway SQL, coverage and
deployment/documentation status.

Changes made for the Phase 17 requirements:

- Added the shared servlet observability library. It canonicalizes or creates
  UUID correlation IDs, places them in MDC for request-scoped logs, propagates
  the value to downstream code and responses, and clears/restores MDC in
  `finally`. Previous gateway production-profile smoke testing confirmed an
  ECS JSON rejection log with a top-level correlation ID; the gateway also
  canonicalizes incoming IDs and returns them in a response header.
- Added Springdoc OpenAPI 3.1.1 to all seven Java services, named `bearerAuth`
  schemes and endpoint security annotations. Public auth/product read
  endpoints remain documented as public. OpenAPI and Swagger UI are enabled
  only for `dev`/`test` and disabled for `prod`.
- Added `health,metrics` exposure, health probe configuration and explicit
  `dev`, `test` and `prod` profile documents. Production placeholders require
  database/Kafka credentials, JWT secret, CORS origins and downstream service
  URLs where relevant. Local Compose and Kubernetes configuration selects
  `dev`.
- Replaced the production gateway's process-local login throttle with an
  atomic Redis-compatible counter. The `prod` profile requires the shared
  store host, port and password, enables TLS by default and fails closed with
  HTTP 503 when the store is unavailable. Local Compose and Kubernetes use an
  internal, ephemeral Valkey instance; this demo setup is not production
  configuration.
- Upgraded the frontend testing toolchain and declared its testing-library
  peer dependency. Full and production-only npm audits now report no
  vulnerabilities.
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
  applies shared production login throttling and adds security headers.
  Services retain backend ownership and role checks.
- Correlation values are UUID-validated before forwarding/logging; no
  credentials, request bodies or authorization tokens are added to the new
  log fields.
- The process-local limiter is retained for development/test defaults only.
  The shared Redis-compatible script, TLS and external failover have not been
  exercised against a live store.
- OpenAPI is available only in development/test and disabled in production.
  Actuator metrics must remain off public ingress.
- The security review is in [security-review.md](security-review.md); its
  production deployment caveats still apply.

### SQL and data integrity

- Reviewed Flyway migrations use `DECIMAL(19,2)` for money and include
  service-local keys/indexes for user, product, inventory, order, payment,
  notification and outbox lookups.
- No sample/demo seed inserts or cross-service foreign keys were found.
- Query-plan and live migration behavior remain unverified without MySQL.

### Quality, tests and coverage

- `.\mvnw.cmd clean verify` passed: 103 tests passed, 28 Docker-dependent
  tests skipped, 0 failures/errors.
- Gateway smoke checks from the prior review passed in `dev` and `prod`:
  OpenAPI/bearer scheme and readiness returned successfully in `dev`; `prod`
  failed fast without the required JWT secret, disabled OpenAPI (404) with
  local test values, and returned 401 plus a matching response/log correlation
  ID for an anonymous business request.
- Frontend build and lint passed; coverage tests passed with 12 tests.
  Frontend coverage measured 48.72% lines, 40.35% branches and 33.17%
  functions. JaCoCo measured 58.02% line and 43.75% branch coverage across
  nine Java modules.
- `npm audit` and `npm audit --omit=dev` both reported 0 vulnerabilities.
- GitHub Security Advisories scanning covered all 218 resolved Maven
  coordinates. It found 10 advisories across four transitive dependencies;
  root dependency management now selects patched versions. A targeted rescan
  of all four patched coordinates found no known vulnerabilities. OWASP
  Dependency-Check remains incomplete because its NVD feed update did not
  finish.
- Maven emitted Byte Buddy dynamic-agent warnings, Hibernate Validator
  container `@Valid` deprecation warnings, and a deprecated API warning from
  an inventory test. The complete warning set is not claimed to be resolved.

## Prioritized follow-up

| Priority | Improvement | Reason |
|---|---|---|
| P1 | Run all 28 skipped container-backed tests and the Compose smoke test | MySQL/Kafka integration, concurrency and full user journeys have not run in this environment. |
| P1 | Complete OWASP Dependency-Check with a working NVD feed and assess its results | The GitHub advisory scan and targeted patch rescan are complete, but Dependency-Check's NVD feed did not finish. |
| P1 | Validate and smoke-test Kubernetes manifests on kind/minikube | No manifest or cluster run was possible here; manifests are local demo examples only. |
| P2 | Exercise the shared login limiter with a Redis/Valkey runtime and multi-replica gateway test | Unit tests cover fail-closed behavior, but the atomic shared-store path, TLS and failover have not run against a live store. |
| P2 | Add production-specific database accounts, backups/restore, TLS, alerting and network policy | Current deployment manifests intentionally use local/demo assumptions. |
| P2 | Raise and enforce service/frontend coverage thresholds | Frontend coverage remains below 50% lines, and no Java aggregate threshold is configured. |

## Paid-options check

`docs/paid-options.md` records Valkey as the local open-source equivalent for a
managed Redis-compatible rate-limit store and directs the user to verify
managed-service pricing. No cloud account, paid API, payment provider or email
provider was used.

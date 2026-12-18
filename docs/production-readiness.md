# Production Readiness Checklist

## Overall disposition: NOT PRODUCTION READY

No deployment was performed. Required container-backed integration, Compose
smoke, Kubernetes runtime and complete Java dependency-scan checks are not
verified; the frontend development/test dependency audit also reports known
advisories. This project must not be represented as production-ready until the
blockers below are resolved and the deployment-specific controls are reviewed.

## Checklist

| Area | Status | Evidence / blocker |
|---|---|---|
| Structured logs and correlation IDs | PASS | Servlet requests use a UUID-only MDC filter with cleanup and response propagation; focused tests pass. A production-profile gateway request emitted ECS JSON with its correlation ID as a top-level field. |
| OpenAPI configuration and JWT scheme | PASS | Springdoc 3.1.1 WebMVC/WebFlux starters and bearer scheme are configured across all seven Java services. Gateway runtime returned its OpenAPI document and `bearerAuth` scheme in `dev`. |
| OpenAPI runtime for all service APIs | UNVERIFIED | Servlet services require database/Kafka configuration for a full runtime smoke test; the local container runtime is unavailable. Production disables Swagger UI and API docs. |
| `dev`, `test`, `prod` profiles | PASS | Every service config defines profile-specific documentation behavior. Compose and local Kubernetes manifests select `dev`. |
| Production configuration fail-fast | PASS | Gateway startup with `prod` and no `JWT_SECRET` failed on the unresolved required placeholder. With non-production test values, the gateway started, returned 404 for OpenAPI and 401 for an unauthenticated business request, and echoed the correlation ID. DB credentials, Kafka endpoints and downstream URLs are required in the relevant `prod` documents. |
| Actuator health/readiness | PASS | Gateway runtime `GET /actuator/health/readiness` returned `UP`; probes are configured in all service application settings. Auth service permits health probe requests. |
| Actuator metrics endpoint | UNVERIFIED | `health,metrics` exposure is configured; live metrics were not scraped from each service. Keep service management endpoints internal. Gateway metrics remain behind JWT validation. |
| Maven build and tests | PASS | `.\mvnw.cmd clean verify`: 102 passed, 28 Docker-dependent tests skipped, 0 failures/errors. |
| Frontend build, lint and tests | PASS | `npm run build`, `npm run lint`, and `npm run test:coverage` passed; 12 tests passed. |
| Java line/branch coverage | PASS (measured) | JaCoCo across nine modules: 58.76% line coverage and 44.60% branch coverage. No minimum coverage gate is configured. |
| MySQL/Kafka integration and concurrency tests | UNVERIFIED | 28 Testcontainers-backed tests were skipped because Docker/Podman are unavailable. |
| Docker image build and Compose smoke test | UNVERIFIED | Docker and Podman are unavailable; neither image build nor `scripts/smoke-compose.mjs` could run. |
| Kubernetes manifest/runtime checks | UNVERIFIED | `kubectl`, kind and minikube are unavailable; no cluster was created or deployed. |
| Frontend dependency audit | FAIL | `npm audit` reports 7 dev/test dependency advisories: 2 critical and 5 moderate. `npm audit --omit=dev` reports 0 vulnerabilities. The available fix requires a breaking Vitest 5 upgrade, which was not applied. |
| Java dependency scan | UNVERIFIED | The prior OWASP Dependency-Check run did not complete its NVD feed update (no API key); no complete Java vulnerability report exists. |
| SQL and schema review | PASS (static) | Migrations were reviewed: money uses `DECIMAL(19,2)`, service-local foreign keys/indexes are present, no cross-service foreign keys or sample seed inserts were found. Live migration execution still needs MySQL. |
| Paid-options documentation | PASS | `docs/paid-options.md` documents managed/paid alternatives, local equivalents and the need for the user to verify current pricing. No paid service or cloud resource was used. |

## Required follow-up before production

1. Upgrade the vulnerable frontend test/coverage dependency tree and rerun the
   full and production-only npm audits.
2. Complete Java dependency scanning with a working NVD feed/API key and
   remediate any findings.
3. Run all skipped Testcontainers tests, build every image and pass the Compose
   smoke test on a machine with Docker Engine or Podman.
4. Validate the Kubernetes manifests and execute the local cluster smoke flow
   with kind or minikube. The current manifests are explicitly local-learning
   configuration, not a production deployment.
5. Before any real production deployment, configure least-privilege database
   accounts, TLS termination, private management endpoints, backups/restore,
   alerting, and a shared or edge login limiter. These are not established by
   this local verification.

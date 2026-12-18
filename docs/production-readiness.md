# Production Readiness Checklist

## Overall disposition: NOT PRODUCTION READY

No deployment was performed. Required container-backed integration, Compose
smoke, Kubernetes runtime and complete Java dependency-scan checks are not
verified. The frontend dependency audits are clean, but these results do not
verify production deployment. This project must not be represented as
production-ready until the blockers below are resolved and the
deployment-specific controls are reviewed.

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
| Shared login rate-limit store | PASS (code/config) | Production profile forces the atomic Redis-compatible limiter, requires host/port/password, enables TLS by default and rejects login with 503 on store failures. Compose and local Kubernetes provide internal Valkey. No Redis-backed runtime test or production failover test was possible. |
| Maven build and tests | PASS | `.\mvnw.cmd clean verify`: 103 passed, 28 Docker-dependent tests skipped, 0 failures/errors. |
| Frontend build, lint and tests | PASS | `npm run build`, `npm run lint`, and `npm run test:coverage` passed; 12 tests passed. |
| Coverage thresholds | FOLLOW-UP | Coverage thresholds are not enforced. Current JaCoCo aggregate is 58.02% lines and 43.75% branches; the frontend measured 48.72% lines, 40.35% branches and 33.17% functions. |
| MySQL/Kafka integration and concurrency tests | UNVERIFIED | 28 Testcontainers-backed tests were skipped because Docker/Podman are unavailable. |
| Docker image build and Compose smoke test | UNVERIFIED | Docker and Podman are unavailable; neither image build nor `scripts/smoke-compose.mjs` could run. |
| Kubernetes manifest/runtime checks | UNVERIFIED | `kubectl`, kind and minikube are unavailable; no cluster was created or deployed. |
| Frontend dependency audit | PASS | `npm audit` and `npm audit --omit=dev` both report 0 vulnerabilities after the Vitest/Vite testing-toolchain upgrade. |
| Java dependency scan | PASS (GitHub Security Advisories) | All 218 resolved Maven coordinates were scanned in batches. Ten advisories across four transitive libraries were fixed through root dependency management; a targeted rescan of the patched coordinates found no known vulnerabilities. OWASP Dependency-Check remains incomplete because its NVD feed update stalled. |
| SQL and schema review | PASS (static) | Migrations were reviewed: money uses `DECIMAL(19,2)`, service-local foreign keys/indexes are present, no cross-service foreign keys or sample seed inserts were found. Live migration execution still needs MySQL. |
| Paid-options documentation | PASS | `docs/paid-options.md` documents managed/paid alternatives, local equivalents and the need for the user to verify current pricing. No paid service or cloud resource was used. |

## Required follow-up before production

1. Complete OWASP Dependency-Check with a working NVD feed/API key and assess
   any additional findings.
2. Run all skipped Testcontainers tests, build every image and pass the Compose
   smoke test on a machine with Docker Engine or Podman.
3. Validate the Kubernetes manifests and execute the local cluster smoke flow
   with kind or minikube. The current manifests are explicitly local-learning
   configuration, not a production deployment.
4. Before any real production deployment, configure least-privilege database
   accounts, TLS termination, private management endpoints, backups/restore,
   alerting, and a secured, highly available shared login-rate-limit store.
   These are not established by this local verification.

# Security Review

## Findings and disposition

| # | Severity | File | Lines | Vulnerability | Confidence |
|---|----------|------|-------|---------------|------------|
| 1 | 🟡 MEDIUM | `services/api-gateway/src/main/java/com/smartecommerce/gateway/security/InMemoryLoginRateLimiter.java`; `services/api-gateway/src/main/resources/application.yml` | 11-55; 134 | A process-local login limiter can be bypassed across gateway replicas. Mitigated for production by selecting an atomic shared Redis-compatible store and returning 503 when it is unavailable; production infrastructure has not been runtime-verified. | 9/10 |
| 2 | ⚪ LOW | `services/api-gateway/src/main/java/com/smartecommerce/gateway/config/CorsConfig.java` | 19-33 | Credentialed CORS would be unsafe with wildcard origins. Configuration now rejects `*` and keeps explicit allowed origins. | 9/10 |
| 3 | ⚪ LOW | `services/api-gateway/src/main/java/com/smartecommerce/gateway/filter/SecurityAndCorrelationFilter.java` | 235-246 | API responses lacked an explicit security-header policy. Gateway and frontend Nginx now set the relevant response headers. | 9/10 |
| 4 | 🔴 CRITICAL | `pom.xml` | 72 | CVE-2026-8763 and CVE-2026-13506 in transitive `bcprov-jdk18on` 1.81.1. Patched by managing version 1.85; targeted advisory rescan is clean. | 9/10 |
| 5 | 🟠 HIGH | `pom.xml` | 62 | CVE-2026-106450, CVE-2026-106449 and CVE-2026-106451 in transitive `lz4-java` 1.11.2. Patched by managing version 1.11.4; targeted advisory rescan is clean. | 9/10 |
| 6 | 🟠 HIGH | `pom.xml` | 77 | CVE-2026-108106, CVE-2026-116590 and CVE-2026-93451 in transitive `snappy-java` 1.1.10.7. Patched by managing version 1.1.10.9; targeted advisory rescan is clean. | 9/10 |
| 7 | 🟡 MEDIUM | `pom.xml` | 67 | CVE-2024-25710 and CVE-2024-26308 in transitive `commons-compress` 1.24.0. Patched by managing version 1.26.0; targeted advisory rescan is clean. | 9/10 |

Finding 1 is mitigated in the production configuration, but the shared-store
availability, failover and external network policy still require deployment
verification. The local memory implementation is retained only for an
unconfigured development/test run.

## Changes and verification

- A GitHub Security Advisories scan of all 218 resolved Maven coordinates
  found 10 advisories affecting four transitive libraries: yawkat LZ4,
  Apache Commons Compress, Bouncy Castle and Snappy Java. Root dependency
  management now selects patched versions (1.11.4, 1.26.0, 1.85 and
  1.1.10.9, respectively). The patched coordinates were rescanned with no
  known advisories remaining. Historical findings and the full version map
  are in [code-quality-report.md](code-quality-report.md). OWASP
  Dependency-Check is still incomplete because its NVD feed update did not
  finish.
- Login requests default to 10 attempts per client address per 60-second
  window. Both values are configurable through
  `LOGIN_RATE_LIMIT_MAX_ATTEMPTS` and `LOGIN_RATE_LIMIT_WINDOW_SECONDS`.
- Production profile forces the Redis-compatible limiter and requires
  `RATE_LIMIT_STORE_HOST`, `RATE_LIMIT_STORE_PORT` and
  `RATE_LIMIT_STORE_PASSWORD`; TLS is enabled by default through
  `RATE_LIMIT_STORE_SSL`. Login counters use an atomic `INCR`/`PEXPIRE` script,
  and client keys are SHA-256 hashed before storage.
- If the shared store errors or returns an invalid counter/TTL result, the
  gateway logs the failure and rejects login with HTTP 503 rather than silently
  allowing attempts.
- Compose and local Kubernetes use an internal, unauthenticated, ephemeral
  Valkey instance for demonstration only. It is not exposed outside their
  private networks and is not production configuration.
- The in-memory development limiter caps tracked clients at 10,000 entries.
  Behind the local private Nginx proxy, it uses the rightmost forwarded address
  appended by that proxy. Forwarded values are trusted only from private,
  loopback or link-local immediate peers.
- Targeted gateway tests pass for in-memory window exhaustion/reset, 429 and
  `Retry-After`, trusted forwarded address handling and fail-closed 503 behavior.
  Redis-backed runtime behavior remains unverified because Docker/Podman are
  unavailable.
- CORS origins containing `*` fail during configuration because credentials
  are enabled. Default origins remain explicit.
- Gateway responses set `X-Content-Type-Options`, `X-Frame-Options`,
  `Referrer-Policy`, `Permissions-Policy` and a restrictive API content
  security policy. Frontend Nginx sets headers for static content and permits
  the configured HTTPS API origin plus the documented local gateway.
- HSTS is intentionally not set by the local HTTP gateway/Nginx. Configure it
  at the HTTPS termination layer.
- Tests cover wildcard CORS rejection and ignored client-supplied `sellerId`.
  Existing gateway JWT, ownership and account-status tests remain in place.

No evidence of credentials or request bodies being written to application logs
was found in the reviewed service logging paths. Existing error responses use
generic messages for authentication failures and avoid returning exception
details.

## Remaining deployment considerations

The auth service must remain private behind the gateway. Production must use a
trusted shared store with restricted network access, TLS, a managed secret and
an availability/backup strategy appropriate to the deployment. Do not trust
client-supplied forwarding headers from untrusted network peers. HSTS must be
configured at HTTPS termination. These deployment controls have not been
verified in a live production environment.

# Security Review

The review identified two hardening gaps. Both were addressed in this phase.

| # | Severity | File | Lines | Vulnerability | Confidence |
|---|----------|------|-------|---------------|------------|
| 1 | 🟡 MEDIUM | `services/auth-user-service/src/main/java/com/smartecommerce/auth/security/SecurityConfig.java` | 36-47 | Public login had no application-level throttling; the gateway now limits by client address and returns 429 with `Retry-After`. | 9/10 |
| 2 | ⚪ LOW | `services/api-gateway/src/main/java/com/smartecommerce/gateway/config/CorsConfig.java` | 19-33 | No explicit HTTP security-header policy was configured; the gateway and frontend Nginx now set response headers. | 9/10 |

## Changes and verification

- Login requests are limited to 10 per client address per 60-second window by
  default. Both values are configurable through
  `LOGIN_RATE_LIMIT_MAX_ATTEMPTS` and `LOGIN_RATE_LIMIT_WINDOW_SECONDS`.
- The in-memory limiter caps tracked clients at 10,000 entries. It is
  process-local, not a distributed limiter. Behind the local private Nginx
  proxy, it uses the rightmost forwarded address appended by that proxy.
  Production deployments with multiple proxy hops or gateway replicas should
  also enforce rate limits at a trusted, shared edge.
- CORS origins containing `*` now fail during configuration because credentials
  are enabled. Default origins remain explicit.
- Gateway responses set `X-Content-Type-Options`, `X-Frame-Options`,
  `Referrer-Policy`, `Permissions-Policy` and a restrictive API content
  security policy. Frontend Nginx sets those headers for static content and
  permits the configured HTTPS API origin plus the documented local gateway.
- HSTS is intentionally not set by the local HTTP gateway/Nginx. Configure it
  at the HTTPS termination layer.
- Tests cover login-window exhaustion/reset, 429 and `Retry-After`, forwarded
  address handling, wildcard CORS rejection, and ignored client-supplied
  `sellerId`. Existing gateway JWT, ownership and account-status tests remain
  in place.

No evidence of credentials or request bodies being written to application logs
was found in the reviewed service logging paths. Existing error responses use
generic messages for authentication failures and avoid returning exception
details.

## Remaining deployment considerations

The auth service must remain private behind the gateway. A process-local
limiter is not sufficient by itself for a horizontally scaled public endpoint;
configure a trusted edge limiter or shared rate-limit store before production.
Do not trust client-supplied forwarding headers from untrusted network peers.

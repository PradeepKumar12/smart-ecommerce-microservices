# PHASE-3: AUTH-USER SERVICE AND API GATEWAY

Create `services/auth-user-service` and finish `services/api-gateway`.

Auth-user-service (own MySQL schema, Flyway):

- Register (ROLE_CUSTOMER only), seller registration (ROLE_SELLER with store name), login, GET /me
- BCrypt passwords, unique email, validation
- JWT generation. JWT_SECRET from environment, startup fails if missing or shorter than 32 bytes
- Role is never accepted from a public request body
- First admin created at startup only if ADMIN_EMAIL and ADMIN_PASSWORD env vars are set
- Publishes UserRegistered through the outbox table

Gateway:

- Routes to services by path (/api/auth/**, /api/products/** ...). Only auth routes are live now
- Validates JWT, passes user id and role as trusted headers, strips any client-supplied copies
- Public: /api/auth/register, /api/auth/login, GET product routes, health
- Basic CORS from environment. Generates correlationId

Rules: generic message for wrong email or password, never log tokens or passwords, 401 vs 403 correct.

Tests: security tests (tampered, expired token, wrong role, header spoofing attempt), Testcontainers MySQL test for the service.

Note: use jakarta.*. Check the Spring Cloud Gateway compatibility with the chosen Boot version first.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Auth and Gateway.

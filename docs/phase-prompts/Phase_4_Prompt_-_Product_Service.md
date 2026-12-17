# PHASE-4: PRODUCT SERVICE

Create `services/product-service` (own schema).

Product: id, sellerId, name, description, price (BigDecimal), status (ACTIVE, DISABLED), createdAt, updatedAt. Stock is NOT here (inventory-service owns it).

APIs:

- Public: GET /api/products (search by name, price range, pagination, whitelisted sorting), GET /api/products/{id}
- ROLE_SELLER: create, update, delete own products only; list own products
- ROLE_ADMIN: list all, disable, delete any

Rules:

- sellerId comes from the trusted gateway header, never from the body
- Another seller's product returns 404
- Suspended sellers cannot create or edit (consume seller status events later)
- Publishes ProductCreated (outbox) so inventory can create a stock record
- Flyway migration with indexes for name and price search

Tests: service, controller, repository (@DataJpaTest with MySQL Testcontainers), ownership tests (seller A vs B), search and pagination tests.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Product Service.

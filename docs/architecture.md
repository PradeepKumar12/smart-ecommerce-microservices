# Architecture Baseline

The system uses database-per-service microservices. Phase 1 establishes the
repository and infrastructure only.

- API Gateway: single external entry point in a later phase
- Common Contracts: shared event and DTO contracts in a later phase
- MySQL: one database per service in later phases
- Kafka: choreography messaging with KRaft mode
- Shared contracts: plain Java 21 event, error, role and topic contracts
- Auth-User service: MySQL, Flyway, JWT, BCrypt and registration outbox
- API Gateway: Spring Cloud Gateway WebFlux, JWT validation and correlation IDs
- Product service: MySQL, Flyway, ownership checks and product event outbox
- Inventory service: MySQL, atomic stock reservations and inventory event outbox
- Order service: MySQL, cart/checkout snapshots, sales projection and order outbox
- Payment service: MySQL, event-derived order snapshots, deterministic local
  simulation, idempotency ledger and payment outbox

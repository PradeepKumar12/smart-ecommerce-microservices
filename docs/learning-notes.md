# Learning Notes

## Phase 1

- A Maven parent POM centralizes Java and Spring dependency versions.
- Child modules inherit build configuration from the parent.
- Spring Boot Actuator exposes operational health endpoints.
- Docker Compose named volumes preserve MySQL and Kafka data across restarts.
- Kafka KRaft mode removes the separate ZooKeeper dependency.

## Phase 2

- Event envelopes separate transport metadata from domain payloads.
- Versioned event names prevent consumers from misreading contract changes.
- `BigDecimal` is safer than `double` or `float` for monetary event values.
- Unknown JSON fields should be tolerated to support backward-compatible rollout.

## Phase 3

- JWT secrets must be validated during startup before a service accepts traffic.
- Gateway header filtering prevents clients from spoofing service identity.
- BCrypt protects password hashes while login remains generic for wrong credentials.
- The outbox stores event publication in the same transaction as the user change.
- Spring Cloud 2025.1.2 is compatible with Spring Boot 4.1.x.

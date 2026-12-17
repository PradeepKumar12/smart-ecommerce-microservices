# Phase 1 Requirements

- Java 21 Maven multi-module repository
- Spring Boot 4.1.3 dependency management
- Gateway and common contracts modules
- Docker Compose MySQL 8 and Kafka KRaft infrastructure
- Gateway actuator health endpoint and smoke test

## Phase 3 Requirements

- Auth-user registration, seller registration, login and current-user endpoint
- BCrypt passwords and unique email constraints
- JWT secret startup validation and role-safe public registration
- Optional startup admin creation
- Transactional `UserRegistered` outbox
- Gateway JWT validation, trusted-header stripping and correlation IDs
- Spring Cloud compatibility and MySQL Testcontainers coverage

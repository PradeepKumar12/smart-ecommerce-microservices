# smart-ecommerce-microservices

Free-tools-only Java 21 / Spring Boot multi-vendor e-commerce platform.

## Phase 1: Repository Bootstrap

This repository now contains the Maven parent build, the API Gateway module,
the Common Contracts module placeholder, and local MySQL/Kafka infrastructure.

## Prerequisites

- Java 21
- Maven 3.9+
- Docker Engine or Podman
- Node.js 24 LTS (for later frontend phases)

## Build

```powershell
mvn clean verify
```

## Run Infrastructure

Copy `.env.example` to `.env`, set local-only values, and run:

```powershell
docker compose up -d
docker compose ps
```

## Gateway

```powershell
mvn -pl services/api-gateway spring-boot:run
```

Health endpoint: `GET http://localhost:8080/actuator/health`

## Phase 3: Auth-User and Gateway

The auth-user service provides customer and seller registration, login, and
`GET /api/auth/me`. Passwords use BCrypt, JWTs use an environment-provided
secret, and registered users publish `UserRegistered` events through an outbox.
The API Gateway validates JWTs, strips spoofed trusted headers, adds correlation
IDs, and routes `/api/auth/**`.

## Phase 2: Shared Contracts

The `libs/common-contracts` module contains plain Java 21 records for the
versioned event envelope, domain event payloads, common error responses, role
constants, and Kafka topic constants. Money is represented by `BigDecimal`.
It has no Spring web dependencies.

## Phase 4: Product Service

The product service owns products and their MySQL schema. It supports public
search and detail APIs, trusted-header seller CRUD, seller listing, and admin
listing, disable and delete operations. Product prices use `BigDecimal`;
inventory remains outside this service. Product creation publishes
`ProductCreated` through a transactional outbox.

Start here: [START-HERE.md](START-HERE.md)

## Phase 5: Inventory Service

The inventory service owns the `inventory_db` schema and product stock outside
the product service. Sellers can set, view and find low stock for their own
products; admins can view all stock. `ProductCreated` creates an initial zero
stock record, `OrderPlaced` reserves stock atomically, and cancellation or
payment failure releases reservations. Stock changes use pessimistic locking,
reservation rows, movement history, processed-event records and an outbox.

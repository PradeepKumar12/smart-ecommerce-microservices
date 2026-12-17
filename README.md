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

## Phase 2: Shared Contracts

The `libs/common-contracts` module contains plain Java 21 records for the
versioned event envelope, domain event payloads, common error responses, role
constants, and Kafka topic constants. Money is represented by `BigDecimal`.
It has no Spring web dependencies.

Start here: [START-HERE.md](START-HERE.md)

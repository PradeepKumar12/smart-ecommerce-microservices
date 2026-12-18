# smart-ecommerce-microservices

## Project Overview

Free-tools-only Java 21 / Spring Boot multi-vendor e-commerce platform.
The project uses Maven, MySQL, Kafka, an API Gateway with JWT authentication,
and a React and TypeScript frontend.

**Table of Contents**

- [Project Overview](#project-overview)
- [Prerequisites](#prerequisites)
- [Quick Start](#quick-start)
- [Build Instructions](#build-instructions)
- [Phase-by-Phase Implementation](#phase-by-phase-implementation)
  - [Phase 1: Repository Bootstrap](#phase-1-repository-bootstrap)
  - [Phase 2: Shared Contracts](#phase-2-shared-contracts)
  - [Phase 3: Auth-User and Gateway](#phase-3-auth-user-and-gateway)
  - [Phase 4: Product Service](#phase-4-product-service)
  - [Phase 5: Inventory Service](#phase-5-inventory-service)
  - [Phase 6: Cart and Order Service](#phase-6-cart-and-order-service)
  - [Phase 7: Simulated Payment Service](#phase-7-simulated-payment-service)
  - [Phase 8: Notification Service](#phase-8-notification-service)
  - [Phase 9: Saga Reliability](#phase-9-saga-reliability)
  - [Phase 10: Seller and Admin APIs](#phase-10-seller-and-admin-apis)
  - [Phase 11: Frontend](#phase-11-frontend)
  - [Phase 12: Integration Testing](#phase-12-integration-testing)
  - [Phase 13: Docker and Compose](#phase-13-docker-and-compose)
  - [Phase 14: Local Kubernetes](#phase-14-local-kubernetes)
  - [Phase 15: AWS-Ready Docs and CI/CD](#phase-15-aws-ready-docs-and-cicd)
  - [Phase 16: Security, Performance and Code Quality](#phase-16-security-performance-and-code-quality)
  - [Phase 17: Production Readiness Review](#phase-17-production-readiness-review)
- [Production Readiness Status](#production-readiness-status)
- [Documentation](#documentation)

## Prerequisites

- Java 21
- Maven 3.9+
- Docker Engine or Podman
- Node.js 24 LTS (for later frontend phases)

## Quick Start

Copy `.env.example` to `.env`, set local-only secrets, then follow the
[Docker Compose deployment](docs/deployment.md) instructions. From the
repository root, start the stack and inspect its services:

```powershell
docker compose up --build -d
docker compose ps
```

Docker runtime verification is incomplete in this environment; see
[Production Readiness Status](#production-readiness-status).

## Build Instructions

From the repository root, run the Maven build:

```powershell
mvn clean verify
```

For frontend work, from `frontend`, copy `.env.example` to `.env.local`,
configure `VITE_API_BASE_URL` as the gateway URL (default
`http://localhost:8080`), then run:

```powershell
npm ci
npm run dev
npm run build
npm run lint
npm test
```

## Phase-by-Phase Implementation

### Phase 1: Repository Bootstrap

This repository contains the Maven parent build, the API Gateway module, the
Common Contracts module placeholder, and local MySQL/Kafka infrastructure.

### Phase 2: Shared Contracts

The `libs/common-contracts` module contains plain Java 21 records for the
versioned event envelope, domain event payloads, common error responses, role
constants, and Kafka topic constants. Money is represented by `BigDecimal`.
It has no Spring web dependencies.

### Phase 3: Auth-User and Gateway

The auth-user service provides customer and seller registration, login, and
`GET /api/auth/me`. Passwords use BCrypt, JWTs use an environment-provided
secret, and registered users publish `UserRegistered` events through an outbox.
The API Gateway validates JWTs, strips spoofed trusted headers, adds correlation
IDs, and routes `/api/auth/**`.

Start the gateway from the repository root:

```powershell
mvn -pl services/api-gateway spring-boot:run
```

Health endpoint: `GET http://localhost:8080/actuator/health`

### Phase 4: Product Service

The product service owns products and their MySQL schema. It supports public
search and detail APIs, trusted-header seller CRUD, seller listing, and admin
listing, disable and delete operations. Product prices use `BigDecimal`;
inventory remains outside this service. Product creation publishes
`ProductCreated` through a transactional outbox.

Start here: [START-HERE.md](START-HERE.md)

### Phase 5: Inventory Service

The inventory service owns the `inventory_db` schema and product stock outside
the product service. Sellers can set, view and find low stock for their own
products; admins can view all stock. `ProductCreated` creates an initial zero
stock record, `OrderPlaced` reserves stock atomically, and cancellation or
payment failure releases reservations. Stock changes use pessimistic locking,
reservation rows, movement history, processed-event records and an outbox.

### Phase 6: Cart and Order Service

The order service owns `order_db`, carts, order snapshots, payment-event
projection and seller sales summaries. Checkout obtains current product details
through the gateway and atomically saves the pending order, its `OrderPlaced`
outbox event and cart clearing. A background publisher sends order events.
Seller refunds use deterministic proportional allocation; see
[API documentation](docs/api-documentation.md) and
[database design](docs/database-design.md) for details.

Checkout does not charge a customer or guarantee stock availability until the
inventory reservation events arrive. Keep internal service ports private:
trusted identity headers are supplied by the gateway.

For local use configure `ORDER_DB_USERNAME`, `ORDER_DB_PASSWORD`,
`ORDER_PRODUCT_API_URL`, `KAFKA_BOOTSTRAP_SERVERS` and the gateway's JWT secret
in your environment. Start MySQL, Kafka, the gateway and product service, then
run the order service. The MySQL initialization script creates `order_db` only
on a new Compose volume; for an existing volume create `order_db` explicitly
before starting the service. Start it from the repository root with:

```powershell
mvn -pl services/order-service -am install -DskipTests
mvn -pl services/order-service spring-boot:run
```

### Phase 7: Simulated Payment Service

The payment service owns `payment_db`, consumes `OrderPlaced` and
`StockReserved`, and accepts payment initiation only after every product in the
order is reserved. The order total and customer owner come from the trusted
order event, never from the client. A configurable deterministic simulator
fails keys beginning with `PAYMENT_SIMULATION_FAIL_KEY_PREFIX` (default
`fail-`); no payment provider or external payment request is used.

Payments are serialized per order, keyed by `Idempotency-Key`, and retain
idempotency response snapshots across retries. Failed payments can be retried
with a new key; admins can refund successful payments with an idempotency key.
`PaymentSucceeded`, `PaymentFailed`, and `PaymentRefunded` use the existing
version-1 payload contracts and a transactional outbox. Retrying does not
itself reserve stock again.

Set `PAYMENT_DB_USERNAME`, `PAYMENT_DB_PASSWORD`,
`PAYMENT_SIMULATION_FAIL_KEY_PREFIX` and `KAFKA_BOOTSTRAP_SERVERS`, then start
the gateway and services. For a fresh Compose MySQL volume, `payment_db` is
created by initialization. On an existing volume, create that schema once
before starting the service. Start it from the repository root:

```powershell
mvn -pl services/payment-service spring-boot:run
```

See [payment API](docs/api-documentation.md#payment-service) and
[database design](docs/database-design.md#payment-service) for details.

### Phase 8: Notification Service

The notification service consumes order and payment events and stores simulated
emails in `notification_db`; it never sends email. A recipient is the customer
ID from order events, not an email address. Admins can list notifications through
the gateway. Event IDs are deduplicated transactionally. Failed messages are
retried and then sent to a notification-specific dead-letter topic.

Set `NOTIFICATION_DB_USERNAME`, `NOTIFICATION_DB_PASSWORD` and
`KAFKA_BOOTSTRAP_SERVERS` before running the service. Fresh Compose MySQL volumes
create `notification_db`; create it separately for an existing volume. Internal
service ports must remain private because the gateway supplies trusted role headers.
See [notification API](docs/api-documentation.md#notification-service) and
[event catalog](docs/event-catalog.md#phase-8-implementation) for retry and
dead-letter handling.

### Phase 9: Saga Reliability

Order, inventory and payment services coordinate through transactional
outboxes. A stock reservation failure cancels the order. A payment failure
releases reserved stock before cancellation. Cancelling a paid order triggers
a simulated refund before stock release; cancelling an unpaid order requests
release directly. Pending orders time out after 15 minutes by default.
Payment initiation remains an explicit customer API call after stock is reserved.

Consumers use processed-event records and bounded retries with service-specific
dead-letter topics. Provision and monitor these topics; out-of-order or
permanently invalid messages may require replay. See the [event catalog](docs/event-catalog.md)
for the flow, configuration and limitations. The Kafka/MySQL integration tests
require Docker or Podman. Full cross-service saga and crash-recovery tests are
not yet implemented.

### Phase 10: Seller and Admin APIs

Sellers can view a dashboard, their own order items and sales reports. Admins
can manage customer and seller account status, moderate products, monitor
orders, stock, payments and notifications, and view platform sales reports.
Admin order status changes are limited to confirmed-to-shipped and
shipped-to-delivered.

The gateway checks account status with auth-user-service on authenticated
requests; an unavailable auth service makes those requests fail closed. Seller
product visibility follows status events asynchronously, so monitor the
product-service dead-letter topic and consumer lag. A previously issued token
can work again after re-enabling the account if it has not expired.
The dashboard calls inventory through the gateway using
`ORDER_INVENTORY_GATEWAY_URL` (default `http://localhost:8080`). See
[API documentation](docs/api-documentation.md) for routes and filters.

### Phase 11: Frontend

The React and TypeScript frontend provides customer shopping and order tracking,
seller product, inventory and sales screens, and admin monitoring and account
management.

Open `http://localhost:5173` and start the gateway and relevant backend
services. Ensure the frontend origin is included in `CORS_ALLOWED_ORIGINS`.
The browser stores the JWT in session storage; never put secrets in `VITE_`
variables. Use HTTPS outside localhost for secure browser APIs and token
transport. Profile editing is not supported by the current API. Checkout
creates a pending order; initiate simulated payment on the order page after
stock reservation. Displayed currency is USD because the API does not provide
a currency field. Amounts beyond safe browser precision are not displayed as
currency or editable in the product form. No real payment is made.

### Phase 12: Integration Testing

The repository includes real MySQL/Kafka Testcontainers tests and a gateway
journey for checkout, simulated payments, notifications, refunds, inventory
sagas, seller reports, concurrency and authorization. Run the suite only when
Docker is available:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .github\integration-tests\run-layer1-tests.ps1
```

See [integration testing](docs/integration-testing.md) for Bash and Windows
commands, prerequisites, coverage and execution results. The tests preserve
Compose volumes and create unique test records. No cloud services or real
payment provider are used.

### Phase 13: Docker and Compose

Dockerfiles are provided for all seven Java services and the React frontend.
The Compose stack includes MySQL, Kafka, the gateway and all application
services. Copy `.env.example` to `.env` and set local-only secrets. The frontend
is served at `http://localhost:3000`; the gateway is at
`http://localhost:8080`. To verify registration, login and product listing
through the gateway, run `node scripts/smoke-compose.mjs`. See
[deployment instructions](docs/deployment.md) for health checks, logs,
configuration and safe volume handling. Docker image builds and runtime smoke
testing have not been verified in this environment because Docker/Podman are
unavailable. The local Compose commands are in [Quick Start](#quick-start).

### Phase 14: Local Kubernetes

Local kind/minikube manifests are in [deploy/k8s](deploy/k8s). They deploy all
services, plus single-replica local MySQL and Kafka StatefulSets, and use
Kustomize to generate a Secret from the ignored local `deploy/k8s/secrets.env`.
See [Kubernetes deployment instructions](docs/kubernetes.md) for cluster
creation, image loading, apply, port-forward, verification, and cleanup.
Kubernetes tooling was unavailable during implementation, so runtime
validation remains unverified.

### Phase 15: AWS-Ready Docs and CI/CD

See [AWS deployment guidance](docs/aws-deployment-guide.md) for a cost-aware
mapping to ECR, ECS/Fargate, RDS MySQL, MSK, ALB, Secrets Manager and CloudWatch.
The [Terraform examples](deploy/aws/terraform/) are **NOT APPLIED** and no AWS
resources are created. CI retains the required `ci-success` check; CD only
publishes images to GHCR on `master` after CI and production-environment
approval, with no cloud deployment.

### Phase 16: Security, Performance and Code Quality

The gateway now applies per-client login throttling, explicit security headers
and fail-fast CORS origin validation. Inventory list endpoints are paginated,
and seller stock queries have supporting Flyway indexes. Customer, seller and
admin frontend areas are lazy-loaded. See the [security review](docs/security-review.md),
[performance report](docs/performance-report.md) and
[code quality report](docs/code-quality-report.md) for measured results and
remaining environment limitations.

### Phase 17: Production Readiness Review

The final review added correlation IDs to servlet-service MDC logs, ECS
structured logging for the `prod` profile, profile-specific OpenAPI
documentation with JWT bearer schemes, and Actuator health probes and metrics.
The `prod` profile requires its database, Kafka, JWT and service-URL settings
from the environment and disables interactive API documentation. See the
[production readiness checklist](docs/production-readiness.md) and
[final review](docs/review-report.md).

## Production Readiness Status

This project is **NOT YET DECLARED PRODUCTION-READY**. The following limitations
remain:

- Docker runtime verification is incomplete. Docker image builds and runtime
  smoke testing have not been verified because Docker/Podman were unavailable.
- Kubernetes runtime verification is incomplete; the required tooling was
  unavailable during implementation.
- The frontend development-tool dependency audit still reports advisories.
- AWS Terraform examples have **NOT BEEN APPLIED**; no AWS resources have been
  created, and production cloud deployment has not been verified.
- No real payment provider is integrated; payments are simulated.
- Production deployment has not been verified.

## Documentation

- [API documentation](docs/api-documentation.md)
- [AWS deployment guidance](docs/aws-deployment-guide.md)
- [Code quality report](docs/code-quality-report.md)
- [Database design](docs/database-design.md)
- [Deployment instructions](docs/deployment.md)
- [Event catalog](docs/event-catalog.md)
- [Final review](docs/review-report.md)
- [Integration testing](docs/integration-testing.md)
- [Kubernetes deployment instructions](docs/kubernetes.md)
- [Performance report](docs/performance-report.md)
- [Production readiness checklist](docs/production-readiness.md)
- [Security review](docs/security-review.md)
- [Terraform examples](deploy/aws/terraform/)
- [START-HERE.md](START-HERE.md)

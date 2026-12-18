# Architecture

## Service map

The React client sends business requests to the API Gateway. Services own
separate MySQL schemas and communicate through HTTP or versioned Kafka events;
they do not read another service's database.

| Component | Port | Data ownership and responsibilities |
|---|---:|---|
| Frontend | 3000 (Compose) / 5173 (Vite) | React + TypeScript customer, seller and admin experiences; uses the gateway API |
| API Gateway | 8080 | JWT validation, role routing, account-status checks, login throttling, trusted identity headers, CORS, security headers and correlation IDs |
| Auth-User Service | 8081 | `auth_user_db`; users, password hashes, account status, JWT issuance and user-event outbox |
| Product Service | 8082 | `product_db`; products, seller ownership, account-status projection and product-event outbox |
| Inventory Service | 8083 | `inventory_db`; stock, reservations, movements, processed events and inventory outbox |
| Order Service | 8084 | `order_db`; carts, price snapshots, orders, seller sales/refunds, processed events and order outbox |
| Payment Service | 8085 | `payment_db`; event-derived order snapshots, payment/idempotency records, processed events and payment outbox; local simulator only |
| Notification Service | 8086 | `notification_db`; customer projection, processed events and simulated notification records; no email is sent |
| Common Contracts | — | Plain Java event, error, role and topic contracts shared by services |
| Shared Observability | — | Servlet filter validates/creates `X-Correlation-Id`, sets MDC for logs, echoes the ID in responses and clears thread-local state |

Service ports are internal in Compose and Kubernetes. Only the gateway is
published to the host in the local Compose stack.

## Event and request flows

```mermaid
flowchart LR
    UI[React client] --> GW[API Gateway]
    GW --> AUTH[Auth-User Service]
    GW --> PRODUCT[Product Service]
    GW --> INVENTORY[Inventory Service]
    GW --> ORDER[Order Service]
    GW --> PAYMENT[Payment Service]
    GW --> NOTIFY[Notification Service]

    AUTH -->|UserRegistered / AccountStatusChanged| K[(Kafka)]
    K -->|AccountStatusChanged| PRODUCT
    PRODUCT -->|ProductCreated| K
    K -->|ProductCreated| INVENTORY

    ORDER -->|OrderPlaced| K
    K -->|OrderPlaced| INVENTORY
    INVENTORY -->|StockReserved / StockReservationFailed| K
    K -->|StockReservationFailed / StockReleaseCompleted| ORDER
    K -->|StockReserved| PAYMENT
    PAYMENT -->|PaymentSucceeded / PaymentFailed / PaymentRefunded| K
    K -->|PaymentSucceeded / PaymentRefunded| ORDER
    K -->|Order and payment events| NOTIFY
    ORDER -->|OrderCancelled| K
    K -->|OrderCancelled / PaymentFailed| PAYMENT
    PAYMENT -->|StockReleaseRequested| K
    K -->|StockReleaseRequested| INVENTORY
    INVENTORY -->|StockReleaseCompleted| K
```

Services that publish events persist the business update and an outbox row in
one local transaction. Consumers record processed event IDs with their local
state change. Delivery is at least once, so consumers are idempotent.
Correlation IDs flow through HTTP requests and event envelopes. Payments,
email delivery and external cloud services are not used; the payment and
notification behavior is simulated locally.

## Data ownership

| Database | Principal tables / models | Important invariants |
|---|---|---|
| `auth_user_db` | `users`, `outbox_events` | BCrypt password hashes; account state/revision; status changes publish transactionally |
| `product_db` | `products`, `outbox_events`, `seller_account_state`, `processed_user_events` | `DECIMAL(19,2)` prices; seller ownership; inactive sellers' products are hidden |
| `inventory_db` | `stock`, `reservation`, `stock_movement`, `inventory_order_state`, `processed_events`, `outbox_events` | No negative stock; locked atomic reservations; release intent blocks late reservations |
| `order_db` | `carts`, `cart_items`, `orders`, `order_items`, `seller_refunds`, `processed_events`, `outbox_events` | Checkout snapshots price and seller; cart clear and order/outbox commit together; monetary values use `DECIMAL(19,2)` |
| `payment_db` | `payment_orders`, `payment_order_items`, `stock_reservations`, `payments`, `payment_idempotency`, `processed_events`, `outbox_events` | Order amount/owner come from events; idempotency and payment state serialize per order; refunds are bounded |
| `notification_db` | `order_recipients`, `processed_events`, `notifications` | Event deduplication and notification storage share a transaction; fixed templates do not copy event payloads |

Foreign keys, where present, stay within the owning service schema. No
cross-service joins or database-level relationships are used. Flyway manages
each service's MySQL migrations.

## Runtime and operations

Spring Boot 4.1.3, Java 21, Spring Cloud Gateway, Kafka KRaft, MySQL Community,
Valkey for shared gateway login rate-limiting, Docker Compose and local
Kubernetes manifests are used. The Actuator
`health`, `health/readiness`, `health/liveness` and `metrics` endpoints are
configured. OpenAPI documents and Swagger UI are enabled for `dev` and `test`;
they are disabled for `prod`. Production structured console logs use ECS JSON
and include the request-scoped `correlationId` MDC field.

The Kubernetes manifests are for local learning only. They use a single
MySQL/Kafka replica, local storage and demo database credentials; see
[Kubernetes deployment notes](kubernetes.md) before using them.

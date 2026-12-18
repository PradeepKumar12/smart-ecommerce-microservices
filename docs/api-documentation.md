# API Documentation

## Integration testing

Gateway-level integration scenarios and the service Testcontainers suite are
documented in [Integration Testing](integration-testing.md). These tests use
test-only accounts and simulated payments; they do not call a real payment
provider.

## Frontend integration

The frontend calls these APIs through `VITE_API_BASE_URL`. Customer checkout
creates a pending order; the order page initiates a simulated payment only when
requested by the customer. Reservation and order-status updates are
asynchronous, so the customer may need to refresh and retry. The current
profile API is read-only. Product prices do not include a currency code; the
frontend currently displays USD.

## API Gateway

### Health

`GET /actuator/health`

Returns HTTP 200 with a status of `UP` when the gateway process is healthy.

### OpenAPI and Actuator

Each service includes a Springdoc OpenAPI 3 specification and Swagger UI. The
dependencies are pinned to [springdoc `3.1.1`](https://github.com/springdoc/springdoc-openapi/releases/tag/v3.1.1),
which targets the Spring Boot 4.1 line. Start a service with the `dev` or `test`
profile to enable its docs:

- OpenAPI JSON: `GET /v3/api-docs`
- Swagger UI: `GET /swagger-ui/index.html`
- Actuator health: `GET /actuator/health`
- Readiness/liveness: `GET /actuator/health/readiness` and
  `GET /actuator/health/liveness`
- Basic metrics: `GET /actuator/metrics`

The services declare an HTTP bearer JWT scheme as `bearerAuth`; protected API
operations are marked accordingly. Public registration, login and product-read
operations remain unmarked. In `prod`, OpenAPI JSON and Swagger UI are disabled.
Service ports are not published by the local Compose stack; use a local module
run or an internal port-forward to view service documentation. The gateway's
OpenAPI spec describes gateway-owned endpoints; the business APIs are
documented by their owning services.

The service management endpoints are intended for internal operations, not
public exposure. Do not route `/actuator/metrics` or service ports through a
public ingress.

## Shared Error Response

Services use `CommonErrorResponse` for JSON error responses:

- `timestamp`
- `status`
- `error`
- `message`
- `path`
- `correlationId`

## Auth-User API

### Register Customer

`POST /api/auth/register`

Public endpoint. The request cannot set a role.

### Register Seller

`POST /api/auth/register/seller`

Public endpoint. Requires `storeName`; the service assigns `ROLE_SELLER`.

### Login

`POST /api/auth/login`

Returns a JWT and user response. Wrong credentials use a generic unauthorized
message. The gateway limits login attempts by client address; the configured
default is 10 attempts per 60 seconds. A blocked request returns HTTP 429 and
includes `Retry-After`.

### Current User

`GET /api/auth/me`

Requires a valid JWT. The gateway passes `X-User-Id` and `X-User-Role` as
trusted headers and removes client-supplied copies.

### Admin Account Management

Admin JWT required through the gateway:

- `GET /api/admin/users?page=0&size=20` (optional `role`, `status`)
- `GET /api/admin/users/{id}`
- `PATCH /api/admin/users/{id}/enable`, `/disable`, or `/suspend`

Only customer and seller accounts are managed. Disabled or suspended accounts
cannot log in or use existing JWTs while inactive. Re-enabling an account
allows an unexpired prior JWT again. The gateway checks auth-user-service on
every authenticated request and responds 503 if that check is unavailable.
Status changes publish an event; seller products are hidden after product-service
processes it, so visibility is eventually consistent. Admins cannot change
their own account status.

## Product API

### Public Search

`GET /api/products`

Query parameters: `name`, `minPrice`, `maxPrice`, `page`, `size`, `sort`.
Sort fields are restricted to `name`, `price`, and `createdAt`.

### Public Product Detail

`GET /api/products/{id}`

Disabled or missing products return 404.

### Seller Product APIs

- `POST /api/products`
- `PUT /api/products/{id}`
- `DELETE /api/products/{id}`
- `GET /api/seller/products`

Seller identity and role come only from trusted gateway headers.

### Admin Product APIs

- `GET /api/admin/products`
- `PATCH /api/admin/products/{id}/disable`
- `DELETE /api/admin/products/{id}`

## Inventory API

### Seller Stock APIs

- `PUT /api/seller/stock/{productId}` sets available quantity
- `GET /api/seller/stock/{productId}` views one owned product
- `GET /api/seller/stock?page=0&size=20` returns a page of owned stock
- `GET /api/seller/stock/low?page=0&size=20` returns a page of owned stock at or below the configured threshold

### Admin Stock API

- `GET /api/admin/stock?page=0&size=20` returns a page of stock records
- `GET /api/admin/inventory?page=0&size=20` supports `sellerId` and `maxQuantity` filters

Paged inventory responses include `content`, `page`, `size`, `totalElements`,
and `totalPages`; page size is limited to 100. All inventory APIs use trusted
`X-User-Id` and `X-User-Role` gateway headers. Negative quantities are rejected
and another seller's stock returns 404.

## Cart and Order Service

Access via the gateway with a customer JWT. The gateway strips incoming identity
headers and supplies `X-User-Id` and `X-User-Role`; the order service must not
be exposed directly to untrusted clients.

| Method and path | Behavior |
|---|---|
| `GET /api/cart` | List the caller's product IDs and quantities |
| `POST /api/cart/items` | Add `{"productId":"<uuid>","quantity":1}`; duplicate returns 409 |
| `PUT /api/cart/items/{productId}` | Set `{"quantity":1}` for an existing item |
| `DELETE /api/cart/items/{productId}` | Remove an existing item |
| `POST /api/orders/checkout` | Create pending order from current product snapshots; clear cart atomically |
| `GET /api/orders?page=0&size=20` | Caller history, newest first; size 1–100 |
| `GET /api/orders/{id}` | Caller order details; other customers receive 404 |
| `POST /api/orders/{id}/cancel` | Cancel caller's pending or confirmed order |
| `PATCH /api/admin/orders/{id}/status` | Admin changes status using `{"status":"SHIPPED"}` |
| `GET /api/seller/sales` | Seller's own aggregate, UTC daily and UTC monthly sales |
| `GET /api/seller/orders?page=0&size=20` | Orders containing the seller's items; only those items are returned |
| `GET /api/admin/sales` | Platform-wide paid, non-cancelled sales and UTC daily/monthly reports |
| `GET /api/admin/orders` | Paginated orders; optionally filter by `status` and `paid` |
| `GET /api/seller/dashboard` | Sales summary and the first 100 seller stock/low-stock records, including page totals |

Quantity must be 1–10,000. Empty checkout and invalid status transitions
return 409; missing cart items return 404. Checkout returns 404 for a missing
or inactive product, 503 for a product service outage/timeout, and 502 for an
invalid product response. Lists of orders include `content`, `page`, `size`,
`totalElements`, and `totalPages`. Sort order is fixed, not client-controlled.

Allowed transitions are `PENDING -> CONFIRMED -> SHIPPED -> DELIVERED`, with
`PENDING` or `CONFIRMED` also able to move to `CANCELLED`. A matching full
`PaymentSucceeded` event confirms a pending order. Admins may only move a
confirmed order to shipped or a shipped order to delivered. Cancellation of a paid
order removes it from sales and asynchronously triggers a simulated refund,
followed by stock release.

Sales expose sold quantity, distinct order count, gross, refunds, and net.
Daily/monthly buckets are based on the order's UTC creation date, not the
payment or refund date. Only paid, non-cancelled orders contribute.

## Payment Service

Payment endpoints are routed through the gateway. The gateway strips client
identity headers and supplies trusted `X-User-Id` and `X-User-Role` headers.
The service uses the `OrderPlaced` snapshot for amount and ownership and
requires matching `StockReserved` events for all distinct order products before
charging. The client cannot provide or override the amount.
Orders marked cancelled by `OrderCancelled` are not payable.

| Method and path | Behavior |
|---|---|
| `POST /api/payments/orders/{orderId}` | Customer initiates payment; requires `Idempotency-Key` |
| `POST /api/payments/orders/{orderId}/retry` | Customer retries a failed payment with a new idempotency key |
| `GET /api/payments/orders/{orderId}` | Customer reads only their own payment |
| `POST /api/admin/payments/{paymentId}/refund` | Admin refunds a successful payment; requires key and `{"reason":"..."}` |
| `GET /api/admin/payments` | Paginated monitoring; optional `status` and `orderId` filters |

Same order/key/operation repeats return the original response snapshot. Reusing
a key for a different operation returns 409. An owner mismatch is concealed
with 404. Missing reservations and invalid state transitions return 409;
missing/invalid headers or request fields return 400.
Retries do not themselves request a new stock reservation; after a payment
failure the saga releases stock and cancels the order.

Simulation is deterministic and local: keys beginning with
`PAYMENT_SIMULATION_FAIL_KEY_PREFIX` (default `fail-`) fail with reason
`SIMULATION_RULE_MATCHED`; set the prefix to an empty value to disable forced
failures. This is a test-only simulation, not a payment provider.
## Notification Service

`GET /api/admin/notifications?page=0&size=20` requires an admin JWT via the
gateway and returns `content`, `page`, `size`, `totalElements`, and `totalPages`.
Optional `type` and `recipient` filters are supported.
Each entry contains `id`, `type`, `recipient`, `subject`, `body`, `relatedId`,
and `createdAt`. Recipient is a customer ID, not an email address. Results are
newest first; page is non-negative and size is 1–100. The internal service must
not be exposed publicly; it trusts the gateway's `X-User-Role` header.

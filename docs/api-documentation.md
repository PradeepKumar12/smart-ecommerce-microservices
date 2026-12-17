# API Documentation

## API Gateway

### Health

`GET /actuator/health`

Returns HTTP 200 with a status of `UP` when the gateway process is healthy.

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
message.

### Current User

`GET /api/auth/me`

Requires a valid JWT. The gateway passes `X-User-Id` and `X-User-Role` as
trusted headers and removes client-supplied copies.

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
- `GET /api/seller/stock` lists all owned stock
- `GET /api/seller/stock/low` lists owned stock at or below the configured threshold

### Admin Stock API

- `GET /api/admin/stock` lists every stock record

All inventory APIs use trusted `X-User-Id` and `X-User-Role` gateway headers.
Negative quantities are rejected and another seller's stock is forbidden.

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

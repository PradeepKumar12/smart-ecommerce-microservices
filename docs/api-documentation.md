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

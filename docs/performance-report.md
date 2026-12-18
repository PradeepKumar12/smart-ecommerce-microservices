# Performance Report

## Inventory pagination and database access

- Seller stock and low-stock endpoints, plus the admin stock list, now return
  `content`, `page`, `size`, `totalElements` and `totalPages`; page sizes are
  limited to 100. Low-stock filtering now runs in the database instead of
  loading every seller row and filtering it in Java.
- Flyway migration `V3__inventory_pagination_indexes.sql` adds indexes for
  `(seller_id, product_id)` and
  `(seller_id, available_quantity, product_id)`. Existing services already
  index the principal product, order, notification, payment and outbox lookup
  paths in their initial migrations.
- `InventoryServiceTest` verifies a seller page uses one paged repository
  invocation. The JPA entities have no relationship mappings, so the reviewed
  list paths do not trigger relationship-driven N+1 fetches. A database-backed
  SQL statement-count/EXPLAIN measurement was not available without MySQL.
- The seller dashboard fetches the first 100 inventory rows and includes total
  counts; the dedicated inventory screen remains pageable.
- The cart response remains a complete per-customer cart resource rather than a
  browse/search listing. Other user-facing list APIs were already paginated.

## Frontend bundle measurement

Measured using `npm.cmd run build` before and after the role-area lazy imports:

| Measurement | Before | After |
|---|---:|---:|
| Initial JavaScript entry bundle (raw) | 351.55 kB | 336.41 kB |
| Initial JavaScript entry bundle (gzip) | 112.71 kB | 109.20 kB |

The initial entry bundle fell by 15.14 kB raw (4.3%) and 3.51 kB gzip (3.1%).
Auth, customer, seller and admin pages are now separate lazy-loaded chunks.
The build reported those route chunks individually; no browser timing or
real-user performance data was collected.

## Runtime capacity observations

- No service overrides Hikari pool sizing in `application.yml`; Spring Boot's
  default maximum is 10 connections per service instance. Six database-owning
  services at one replica each can therefore use up to 60 pooled connections.
  Size each service pool against the database connection budget and replica
  count, retaining headroom for migrations and operations.
- Kafka listener concurrency is not explicitly configured; Spring Kafka uses
  one consumer thread per listener container by default. Keep it aligned with
  topic partition counts and database capacity before increasing concurrency.
- `k6`, JMeter and Docker were unavailable, so no load test, live SQL EXPLAIN,
  or Testcontainers-backed performance measurement was run.

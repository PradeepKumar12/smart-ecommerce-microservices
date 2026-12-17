# PHASE-5: INVENTORY SERVICE

Create `services/inventory-service` (own schema).

Tables: stock (productId, sellerId, availableQuantity, version), reservation (orderId, productId, quantity, status), movement history.

Features:

- Create stock record on ProductCreated event (consumer, idempotent)
- Seller: set and view stock for own products, low-stock list (threshold from config)
- Admin: view all stock
- Reserve stock for an order (consumes OrderPlaced) with atomic update (`... WHERE available_quantity >= :qty`) or locking. Publishes StockReserved or StockReservationFailed
- Release stock on OrderCancelled or PaymentFailed. Publishes StockReleased

Rules:

- Stock never negative. Duplicate events do not double-reserve (processed-event table)
- Reservation is all-or-nothing per order

Tests: concurrency test (many threads, last units), duplicate event test, release test, Kafka Testcontainers test.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Inventory Service.

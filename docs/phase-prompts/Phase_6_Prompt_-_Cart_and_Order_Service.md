# PHASE-6: CART AND ORDER SERVICE

Create `services/order-service` (own schema).

Cart: add, update quantity, remove, view. Cart belongs to the authenticated user from the trusted header.

Checkout:

- Fetch current product price and seller through product-service (REST with timeout and clear error handling)
- Create Order (PENDING) and OrderItems with snapshot: productId, productName, unitPrice, quantity, lineTotal, sellerId
- Publish OrderPlaced (outbox) in the same transaction. Clear the cart

Order APIs: history, details, cancel (only PENDING or CONFIRMED). Status flow: PENDING, CONFIRMED, SHIPPED, DELIVERED, CANCELLED. Reject invalid transitions with 409. Another user's order returns 404.

Seller read models (built from order and payment events, BigDecimal only):

- Sold quantity, total orders, daily and monthly sales, gross, refunds, net revenue
- Cancelled or unpaid orders are not sales. Duplicate events do not inflate numbers

Tests: service, controller, ownership, checkout rollback, status transitions, read model tests (refund, cancellation, duplicate event).

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Order Service.

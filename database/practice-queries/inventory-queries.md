# Inventory Practice Queries

## Problem 1: Find low-stock products for one seller

```sql
SELECT product_id, available_quantity, updated_at
FROM inventory_db.stock
WHERE seller_id = 'seller-100'
  AND available_quantity <= 5
ORDER BY available_quantity ASC, product_id ASC;
```

Explanation:

Filters the seller-owned stock table using the low-stock threshold and sorts
the smallest quantities first.

Expected Output:

Zero or more low-stock products owned by `seller-100`.

## Problem 2: Find active reservations for an order

```sql
SELECT order_id, product_id, quantity, status, created_at
FROM inventory_db.reservation
WHERE order_id = 'order-100'
  AND status = 'RESERVED'
ORDER BY product_id ASC;
```

Explanation:

Lists only reservations that still hold stock for the selected order.

Expected Output:

One row per product reserved for `order-100`; it may contain no rows if none
are reserved or all were released.

## Problem 3: Find orders with release intent

```sql
SELECT order_id, release_requested, outbox_sequence
FROM inventory_db.inventory_order_state
WHERE release_requested = TRUE
ORDER BY order_id;
```

Explanation:

Shows the inventory service's local release markers and the latest outbox
sequence allocated to each order.

Expected Output:

Zero or more orders for which inventory release has been requested.

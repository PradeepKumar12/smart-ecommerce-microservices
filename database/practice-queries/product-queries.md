# Product Practice Queries

## Problem 1: Search active products by name and price

```sql
SELECT id, seller_id, name, price, created_at
FROM product_db.products
WHERE status = 'ACTIVE'
  AND name LIKE '%camera%'
  AND price BETWEEN 500.00 AND 1000.00
ORDER BY price ASC
LIMIT 20;
```

Explanation:

Filters active products using name and inclusive price bounds, then returns
the lowest-priced matches first.

Expected Output:

Up to 20 active matching products.

## Problem 2: Find one seller's pending product events

```sql
SELECT o.event_id, o.event_type, o.created_at
FROM product_db.outbox_events o
WHERE o.status = 'PENDING'
ORDER BY o.created_at ASC;
```

Explanation:

Lists pending product events in publication order for delivery diagnosis.

Expected Output:

Zero or more pending ProductCreated events.

# Order SQL Practice

Run against the order service's MySQL schema.

## 1. Customer order history

**Problem:** Find the latest orders for one customer.

**Query:**
```sql
SELECT id, status, total_amount, created_at
FROM orders
WHERE customer_id = 'customer-id'
ORDER BY created_at DESC, id DESC
LIMIT 20;
```

**Explanation:** The customer and creation-time index supports owned history.

**Expected Output:** Up to 20 orders, newest first, for that customer only.

## 2. Seller gross on paid orders

**Problem:** Calculate a seller's gross from paid, non-cancelled orders.

**Query:**
```sql
SELECT i.seller_id, SUM(i.quantity) AS sold_quantity,
       COUNT(DISTINCT o.id) AS total_orders, SUM(i.line_total) AS gross
FROM orders o
JOIN order_items i ON i.order_id = o.id
WHERE i.seller_id = 'seller-id' AND o.paid = TRUE AND o.status <> 'CANCELLED'
GROUP BY i.seller_id;
```

**Explanation:** Item snapshots retain the purchase-time price; this query
shows gross before refunds.

**Expected Output:** One aggregate row for the seller, or no rows when there
are no qualifying sales.

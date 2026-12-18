# Notification Service SQL Practice

## Problem

Count simulated notifications by event type for one customer.

## Query

```sql
SELECT type, COUNT(*) AS notification_count
FROM notifications
WHERE recipient = 'customer-id'
GROUP BY type
ORDER BY type;
```

## Explanation

The query uses the notification service's local records and groups them by
their originating event type.

## Expected Output

Zero or more rows containing an event type and its notification count.

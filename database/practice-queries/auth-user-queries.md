# Auth-User Practice Queries

## Find inactive sellers

Problem: List seller accounts that are disabled or suspended.

```sql
SELECT id, account_status, status_revision
FROM auth_user_db.users
WHERE role = 'ROLE_SELLER' AND account_status IN ('DISABLED', 'SUSPENDED')
ORDER BY id;
```

Explanation: Uses only the auth-owned account state and avoids password hashes.

Expected Output: Zero or more seller IDs with their current status and revision.

## Problem 1: Find active sellers

Query:

```sql
SELECT id, email, store_name, created_at
FROM auth_user_db.users
WHERE role = 'ROLE_SELLER'
ORDER BY created_at DESC;
```

Explanation:

Filters the auth-user table by the seller role and shows the most recently
created sellers first.

Expected Output:

One row per seller account, ordered from newest to oldest.

## Problem 2: Find pending outbox events

Query:

```sql
SELECT event_id, event_type, topic, attempts, created_at
FROM auth_user_db.outbox_events
WHERE status = 'PENDING'
ORDER BY created_at ASC;
```

Explanation:

Returns unpublished events in publication order so operators can diagnose
delivery backlog or repeated failures.

Expected Output:

Zero or more pending event rows, oldest pending event first.

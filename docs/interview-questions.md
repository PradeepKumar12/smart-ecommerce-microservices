# Interview Questions

## Phase 16

1. Why should a credentialed CORS policy reject wildcard origins at startup?
2. What proxy-trust assumptions affect per-client rate limiting at an API gateway?
3. How do a composite index and server-side pagination improve a filtered inventory list?
4. Why should a database connection-pool limit be sized across all service replicas?

## Phase 12

1. Why should a microservice integration suite include both service-level
   database/broker tests and a gateway-level user journey?
2. How can an idempotency key and processed-event table protect different
   boundaries of a payment-and-inventory saga?

## Phase 11

1. Why must the server enforce roles even when routes are protected in React?
2. Why should a payment retry reuse its idempotency key after a network failure?

## Phase 10

1. Why must a seller's order view filter items as well as orders?
2. How can joining refunds directly to order items distort sales totals?

## Phase 9

1. How does an outbox recover when a service crashes after committing its database transaction?
2. How can an inventory service prevent an out-of-order reservation after a release?
3. Why must a cancellation and concurrent payment be serialized before issuing a refund?

1. Why does a microservices repository use database-per-service boundaries?
2. What is the role of a Maven parent POM?
3. Why would a gateway expose health while protecting business endpoints?
4. Why does Kafka KRaft mode remove the ZooKeeper dependency?
5. Why should event envelopes contain correlation and event identifiers?
6. How can producers and consumers tolerate additive event changes?
7. Why validate JWT signature and expiration at the gateway and in the auth service?
8. Why is a transactional outbox important for registration events?
9. How does stripping forwarded identity headers prevent identity spoofing?
10. Why should a public product API hide disabled products?
11. Why is seller ownership represented by a header only after gateway validation?
12. How does pessimistic locking prevent overselling under concurrent orders?
13. Why should a multi-item order reservation be committed atomically?
14. How does a processed-event table make Kafka consumption idempotent?
15. What is the difference between an available quantity and a reservation?

## Phase 6

- Why should checkout obtain a fresh product price rather than trusting a cart?
- Why is an order-level partial refund insufficient to identify seller revenue?
- Why must an outbox publisher tolerate duplicate Kafka delivery?
- How does a locked cart prevent simultaneous duplicate checkouts?

## Phase 7

- Why should a payment service never trust an amount supplied by the browser?
- How does a unique idempotency key plus a per-order row lock handle concurrent
  duplicate requests?
- Why retain the response associated with an old key after retrying a failed
  payment?
- How does the transactional outbox avoid recording a payment result without
  its corresponding Kafka event?
## Notification Service

1. Why should processed event IDs and notification records share a transaction?
2. How can events from two Kafka topics arrive out of order, and how should a
   dead-letter message be replayed?

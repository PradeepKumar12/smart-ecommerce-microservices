# PHASE-8: NOTIFICATION SERVICE

Create `services/notification-service` (own schema).

Consume events and simulate emails (no SMTP, no email provider):

- OrderPlaced / OrderConfirmed: order confirmation
- PaymentSucceeded: payment success
- PaymentRefunded: refund notice
- Order status changes

Store each simulated notification (type, recipient, subject, body, relatedId, createdAt). Admin can list them (paginated) through an API.

Rules:

- Idempotent consumer: the same event never creates two notifications
- A notification failure must never block other services
- Dead-letter topic for events that keep failing
- No passwords or tokens in bodies

Tests: consumer tests with Kafka Testcontainers, duplicate event test, failure and dead-letter test.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Notification Service.

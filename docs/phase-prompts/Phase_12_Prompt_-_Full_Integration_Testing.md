# PHASE-12: FULL INTEGRATION TESTING

End-to-end tests against real MySQL and Kafka (Testcontainers) or the docker-compose stack. Fix only real bugs and report each one.

Scenarios:

- Customer register, login, add to cart, checkout, payment success, order confirmed, notification stored
- Seller creates product, customer buys it, seller report and earnings match order and payment records
- Stock reserved and released on cancellation or payment failure
- Refund flow, with seller net revenue reduced exactly once
- Duplicate Idempotency-Key and duplicate events
- Role access matrix across all services via the gateway
- Concurrent purchase of the last unit
- One service down (for example notification-service): order flow still works
- Negative cases: empty cart, invalid transitions, expired token, seller touching another seller's data

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Integration Testing.

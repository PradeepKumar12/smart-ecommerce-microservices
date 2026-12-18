# Integration Testing

Phase 12 combines real-resource service tests with a gateway-level journey.
See the [integration test plan](../.github/integration-tests/integration-test-plan.md)
and [execution summary](../.github/integration-tests/integration-test-summary.md)
for coverage, prerequisites and results.

From the repository root, run the Layer 1 suite:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .github\integration-tests\run-layer1-tests.ps1
```

```bash
bash .github/integration-tests/run-layer1-tests.sh
```

The runner requires Docker, starts only the Compose MySQL and Kafka dependencies,
and preserves their named volumes. It packages and starts each Spring Boot
service locally, executes the scenarios through the API Gateway, and writes
service logs to `.github/integration-tests/logs/`. The gateway journey creates
unique test users/products and does not clear or delete existing data.

The `Layer1` Maven tag selects MySQL/Kafka Testcontainers tests. The gateway
journey also verifies the running services together; it is not run by Maven's
default `verify` lifecycle. This phase configures Kafka for the host-run
services. Container-to-container service networking is a later deployment
concern.

The Phase 12 Maven build passed with **90 passed, 28 skipped, and 0 failed**.
The skipped tests require Docker or an explicitly configured isolated local
MySQL database. The gateway journey was not executed in this environment
because neither Docker nor Podman is installed.

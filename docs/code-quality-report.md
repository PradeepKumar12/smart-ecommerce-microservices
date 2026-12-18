# Code Quality Report

## Checks run

| Check | Result |
|---|---|
| `.\mvnw.cmd clean verify` | Passed; 131 tests discovered, 103 passed, 0 failures/errors, 28 Docker-dependent tests skipped |
| Java JaCoCo | Reports generated for all modules; aggregate line coverage 58.02%, branch coverage 43.75% |
| `npm.cmd run build` | Passed; TypeScript check and Vite production build succeeded |
| `npm.cmd run lint` | Passed |
| `npm.cmd run test:coverage` | Passed; 12 tests, 48.72% lines, 40.35% branches, 33.17% functions |
| `npm.cmd audit` | Passed; 0 vulnerabilities |
| `npm.cmd audit --omit=dev` | Passed; 0 vulnerabilities |

Java line coverage by module: common-contracts 22.22%, shared-observability
62.96%, api-gateway 77.01%, auth-user-service 36.27%, product-service 55.72%,
inventory-service 64.53%, order-service 61.84%, payment-service 53.51% and
notification-service 55.56%. Coverage is limited by Testcontainers suites
skipped when Docker was unavailable.

## Dependency findings

The previously reported npm advisories in the Vitest/Vite testing toolchain
were remediated by upgrading the toolchain and adding the required
`@testing-library/dom` peer dependency. Both the complete and production-only
audits now report zero vulnerabilities.

GitHub Security Advisories scanning covered all 218 resolved Maven coordinates
in batches. It identified 10 advisories across four transitive dependencies:
`at.yawk.lz4:lz4-java` (1.11.2), `org.apache.commons:commons-compress`
(1.24.0), `org.bouncycastle:bcprov-jdk18on` (1.81.1) and
`org.xerial.snappy:snappy-java` (1.1.10.7). Root `pom.xml` now manages these
at 1.11.4, 1.26.0, 1.85 and 1.1.10.9 respectively. A post-fix advisory scan
of all four patched coordinates returned no known vulnerabilities, and the
Maven dependency tree confirms the selected versions across consuming
modules.

OWASP Dependency-Check 13.1.0 was also started for Maven dependencies. Without
an NVD API key, its first-run feed update repeatedly reported request failures
and stalled at 290,000 of 449,829 records (about 64%). The run was stopped;
that scanner's report remains incomplete and is not a clean result.

## Warnings and unavailable checks

- Mockito/Byte Buddy emitted a JDK warning about dynamic Java-agent loading;
  this is a test-tool/runtime compatibility warning, not a compilation error.
- Docker/Podman was unavailable, so 28 Testcontainers tests and live database
  or Kafka performance checks were skipped.
- SonarQube/SonarScanner, SpotBugs, PMD, Checkstyle, k6 and JMeter were not
  installed. ESLint, Maven verification and JaCoCo were run.
- No compiler errors, TypeScript errors or lint errors remained.

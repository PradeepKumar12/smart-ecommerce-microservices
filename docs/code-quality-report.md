# Code Quality Report

## Checks run

| Check | Result |
|---|---|
| `.\mvnw.cmd clean verify` | Passed; 126 tests discovered, 0 failures/errors, 28 Docker-dependent tests skipped |
| Java JaCoCo | Reports generated for all modules; aggregate line coverage 58.77%, branch coverage 44.22% |
| `npm.cmd run build` | Passed; TypeScript check and Vite production build succeeded |
| `npm.cmd run lint` | Passed |
| `npm.cmd run test:coverage` | Passed; 12 tests, 52.85% statements/lines, 69.86% branches, 40.36% functions |
| `npm.cmd audit` | Failed with 7 development-tool dependency advisories: 2 critical and 5 moderate |
| `npm.cmd audit --omit=dev` | Passed; 0 production dependency vulnerabilities |

Java line coverage by module: common-contracts 22.22%, api-gateway 91.22%,
auth-user-service 36.63%, product-service 55.93%, inventory-service 64.72%,
order-service 61.78%, payment-service 53.65%, notification-service 55.22%.
Coverage is limited by Testcontainers suites skipped when Docker was unavailable.

## Dependency findings

The full npm audit findings are in the Vitest test/coverage dependency tree,
including `tinypool` (critical prototype-pollution-to-RCE advisories),
`@vitest/mocker`, `glob`, `test-exclude` and `minimatch`. The audit's proposed
automatic fix requires a major Vitest/coverage-provider upgrade. No automatic
major upgrade was applied. Reassess and upgrade this toolchain in a separate
change; production dependencies audited clean.

OWASP Dependency-Check 13.1.0 was started for Maven dependencies. Without an
NVD API key, its first-run feed update repeatedly reported request failures and
stalled at 290,000 of 449,829 records (about 64%). The run was stopped; no
completed Java vulnerability report is available. This is an incomplete scan,
not a clean result.

## Warnings and unavailable checks

- Mockito/Byte Buddy emitted a JDK warning about dynamic Java-agent loading;
  this is a test-tool/runtime compatibility warning, not a compilation error.
- Docker/Podman was unavailable, so 28 Testcontainers tests and live database
  or Kafka performance checks were skipped.
- SonarQube/SonarScanner, SpotBugs, PMD, Checkstyle, k6 and JMeter were not
  installed. ESLint, Maven verification and JaCoCo were run.
- No compiler errors, TypeScript errors or lint errors remained.

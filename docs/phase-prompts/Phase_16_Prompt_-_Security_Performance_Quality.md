# PHASE-16: SECURITY, PERFORMANCE AND CODE QUALITY

Security:

- JWT validation, algorithm and expiry, header spoofing at the gateway, role and ownership checks on every endpoint
- CORS from environment (no wildcard with credentials), security headers, login rate limiting
- Secure error handling (no stack traces), no sensitive data in logs and events
- Dependency vulnerabilities: OWASP Dependency-Check and npm audit. Report findings, do not auto-upgrade major versions
- Security tests (IDOR, mass assignment, tampered token)

Performance (measure before and after, record in docs/performance-report.md):

- Query analysis, indexes through Flyway, N+1 prevention with query-count tests
- Pagination everywhere, Kafka consumer concurrency settings, connection pool sizing
- Frontend lazy loading per role area
- Load check with k6 or JMeter if installed (do not install without permission)

Code quality:

- SonarQube Community if it runs locally, otherwise SonarLint, SpotBugs, PMD, Checkstyle, ESLint. Report what was actually run
- Fix real issues, do not suppress legitimate warnings, verify references before deleting code
- Coverage with JaCoCo and Vitest

Generate docs/security-review.md, docs/performance-report.md, docs/code-quality-report.md.

Stop after Security, Performance and Quality.

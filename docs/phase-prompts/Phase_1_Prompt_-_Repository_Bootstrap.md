# PHASE-1: REPOSITORY BOOTSTRAP

Inspect the repository. Do not regenerate anything that exists.

Git: work on feature/phase-01-bootstrap created from development (see docs/git-workflow.md).
Keep the existing .github/, .githooks/, .gitattributes and docs/git-workflow.md.

Create:

- Maven parent pom (multi-module, Java 21, Spring Boot latest OSS-supported 4.1.x, dependency management)
- Empty module folders: libs/common-contracts and services/api-gateway (only these two for now)
- docker-compose.yml with MySQL 8 and Apache Kafka (KRaft). Named volumes, health checks, ports from .env
- .env.example (placeholders only), .gitignore (target/, node_modules/, .env, *.log, IDE files)
- README.md, docs/ (requirements, architecture, learning-notes, interview-questions, paid-options)
- docs/paid-options.md with a table header: Option | Why normally used | Free equivalent used | Verify pricing yourself

Add:

- GET /actuator/health on the gateway module with a smoke test

Check: Java 21, Maven, Docker or Podman versions. If Docker is missing, report UNVERIFIED for compose steps.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after bootstrap.

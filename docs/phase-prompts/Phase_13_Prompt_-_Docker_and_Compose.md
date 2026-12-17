# PHASE-13: DOCKER IMAGES AND COMPOSE

Check Docker or Podman first. If unavailable, prepare files and mark every step UNVERIFIED.
Check licensing: if Docker Desktop may need a paid license for the user's organization, recommend Docker Engine in WSL2, Podman or Rancher Desktop and note it in docs/paid-options.md.

Create:

- One multi-stage Dockerfile per service (Java 21 JRE runtime, non-root user, layered jars)
- Frontend Dockerfile (build, then nginx, /api proxied to the gateway)
- docker-compose.yml with all services, MySQL, Kafka, networks, depends_on with health checks
- .dockerignore files, .env based configuration, no secrets in images or compose

Document build, run, stop, logs and troubleshooting in docs/deployment.md.
Verify the whole stack with a smoke script (register, login, list products). Report real results.

Use only free tools. Update README.md and docs/. Run `mvn clean verify` (and `npm run build` if frontend changed) and report real results.

Stop after Docker.

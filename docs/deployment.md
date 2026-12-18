# Local Docker Compose Deployment

This Compose setup is for local development and demonstration, not production.
It builds seven Java 21 service images and the React frontend, then runs them
with MySQL Community, Kafka in KRaft mode and Valkey for shared login
rate-limiting. Application containers use a non-root user and share a private
Compose network. Only the gateway, frontend, MySQL and Kafka ports are
published, bound to localhost; Valkey is internal and has no persistent data.

## Prerequisites

- Docker Engine with Docker Compose v2, or a compatible Podman Compose setup
- Java 21 and Maven 3.9+ only when building or testing outside containers
- Node.js 24+ only to run the smoke test
- Free disk space for Maven dependencies, Node modules and container images

Docker Desktop licensing can vary by organization. Review
[paid options](paid-options.md) and use Docker Engine in WSL2 or Podman if
Docker Desktop is not appropriate.

## Configure and start

From the repository root, copy `.env.example` to `.env` and replace the local
MySQL password and JWT secret. `JWT_SECRET` must be at least 32 bytes. Keep
`.env` local; it is ignored by Git. Do not use production credentials here.
Optional `ADMIN_EMAIL` and `ADMIN_PASSWORD` values configure a local admin
account. Compose activates the `dev` Spring profile for Java services, which
enables service-local OpenAPI documents and Swagger UI. The gateway uses the
internal Valkey service for login rate-limiting. These local manifests are not
production configuration; production deployments must activate `prod` and
provide each service's required database, Kafka, JWT and service-URL
environment values. The gateway production profile also requires
`RATE_LIMIT_STORE_HOST`, `RATE_LIMIT_STORE_PORT` and
`RATE_LIMIT_STORE_PASSWORD`; TLS is enabled by default and can be controlled
with `RATE_LIMIT_STORE_SSL`.

PowerShell:

```powershell
Copy-Item .env.example .env
# Edit .env and set MYSQL_ROOT_PASSWORD and JWT_SECRET before continuing.
docker compose config --quiet
docker compose up --build -d
docker compose ps
```

Bash:

```bash
cp .env.example .env
# Edit .env and set MYSQL_ROOT_PASSWORD and JWT_SECRET before continuing.
docker compose config --quiet
docker compose up --build -d
docker compose ps
```

Wait until all application services report `healthy`. Default endpoints:

| Component | Local address |
|---|---|
| Frontend | `http://localhost:3000` |
| API gateway | `http://localhost:8080` |
| Gateway health | `http://localhost:8080/actuator/health` |
| Gateway OpenAPI (dev profile) | `http://localhost:8080/v3/api-docs` |
| MySQL | `localhost:3306` |
| Kafka host listener | `localhost:9092` |
| Valkey | Internal only (`valkey:6379` on the Compose network) |

Set `FRONTEND_HOST_PORT`, `GATEWAY_HOST_PORT`, `MYSQL_HOST_PORT`,
`KAFKA_HOST_PORT` or `KAFKA_CONTROLLER_HOST_PORT` in `.env` to change published
ports. Host-run Kafka clients use `localhost:9092`; containers use
`kafka:29092`.

The Compose stack uses the MySQL root account for all application services to
keep local setup simple. Do not reuse this arrangement in a shared or
production environment. Services launched directly on the host use their
individual `*_DB_USERNAME` and `*_DB_PASSWORD` settings from `.env`; configure
those to match the local MySQL account.

## Smoke test

With the stack healthy and Node.js 24+ installed, run from the repository root:

```powershell
node scripts/smoke-compose.mjs
```

The script registers a unique customer, logs in, and requests the paginated
product listing through the gateway. It prints pass/fail steps but never prints
the password or JWT. It leaves the generated customer record in the local
database. Set `SMOKE_BASE_URL` when the gateway is published on a non-default
port.

## Logs and health

```powershell
docker compose ps
docker compose logs --follow api-gateway auth-user-service product-service
docker compose logs --follow mysql kafka
docker compose logs --tail 200 order-service
```

Use `docker compose ps` to see health status. If a service is unhealthy, inspect
its logs and confirm MySQL and Kafka are healthy first. Check that the host
ports are free and that `.env` contains both required secrets. On an existing
MySQL volume, changing `MYSQL_ROOT_PASSWORD` in `.env` does not change the
password already stored in that database.

## Stop and data cleanup

Stop and remove the containers while preserving database and Kafka data:

```powershell
docker compose down
```

Named volumes `mysql-data` and `kafka-data` persist across restarts. Removing
them permanently deletes local database records and Kafka data. Only when a
full local reset is intended, explicitly remove those volumes:

```powershell
docker compose down --volumes
```

## Verification status

Docker and Podman were unavailable in the implementation environment. Compose
configuration validation, container image builds, stack startup and the smoke
test are therefore **UNVERIFIED** here; run the commands above on a machine
with a container runtime before relying on the stack.

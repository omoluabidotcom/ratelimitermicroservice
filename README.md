# Rate Limiter Service

## What Is Included

- Spring Boot 4.1.0 application (Java 21, Maven)
- Docker Compose development stack:
  - PostgreSQL
  - Redis
  - Kafka (KRaft)
  - Kafka UI
  - Redis Commander
- Actuator health endpoint (`/actuator/health`)
- Baseline externalized configuration via environment variables
- Client quota management (`/clients` CRUD)
- Local token bucket reference implementation
- Redis-backed distributed token bucket with Lua-scripted atomic token consumption, refill, and expiration
- Rate limit check API: `POST /rate-limit/check`
- Asynchronous Kafka publishing for approved checks (`approved-requests` topic)
- Analytics APIs: `/analytics/client/{id}`, `/analytics/trends`, `/analytics/summary`
- Vaadin dashboard (`/dashboard`)
## Profiles

- `dev` (default): Docker Compose integration enabled
- `test`: Docker Compose integration disabled for fast and isolated tests
- `prod`: Docker Compose integration disabled

Set a profile with `SPRING_PROFILES_ACTIVE`.

## Run Locally

1. Start infrastructure:

```powershell
docker compose up -d
```

2. Run the app:

```powershell
.\mvnw.cmd spring-boot:run
```

3. Verify health:

```powershell
curl http://localhost:8080/actuator/health
```

## Test

```powershell
.\mvnw.cmd test
```

## Infrastructure Endpoints

- Kafka UI: `http://localhost:8085`
- Redis Commander: `http://localhost:8086`
- PostgreSQL: `localhost:5433`
- Redis: `localhost:6379`
- Kafka: `localhost:9092`

## Example Rate Limit Check

```powershell
curl -X POST "http://localhost:8080/rate-limit/check" `
  -H "Content-Type: application/json" `
  -d '{"clientId":"client-a","requestId":"req-1","timestamp":"2026-07-18T12:00:00Z"}'
```


# Rate Limiter Service

Milestone 1 bootstrap for a distributed rate limiter platform.

## What Is Included

- Spring Boot 4.1.0 application (Java 21, Maven)
- Docker Compose development stack:
  - PostgreSQL
  - Redis
  - Kafka (KRaft)
  - Kafka UI
  - Redis Commander
- Spring profiles (`dev`, `test`, `prod`)
- Actuator health endpoint (`/actuator/health`)
- Baseline externalized configuration via environment variables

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
- PostgreSQL: `localhost:5432`
- Redis: `localhost:6379`
- Kafka: `localhost:9092`

## Notes

This milestone intentionally focuses on bootstrapping only. Domain modeling, rate-limiting algorithms, Redis Lua logic, and APIs are introduced in later milestones.


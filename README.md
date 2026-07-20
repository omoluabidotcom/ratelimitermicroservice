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
- Observability stack (Micrometer + Prometheus + Grafana)

## Horizontal Scaling

Milestone 14 adds a Docker Compose topology with three application instances
(`rate-limiter-1`, `rate-limiter-2`, `rate-limiter-3`) behind an Nginx load
balancer.

Shared state is still enforced by Redis, so the global quota remains correct
even when requests are routed to different instances.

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

## Run the Horizontally Scaled Stack

Start the full multi-instance stack:

```powershell
docker compose up -d --build
```

> If you already have the app running from IntelliJ on port `8080`, stop it
> first or change the published load-balancer port in `compose.yaml`.

Endpoints:

- Load balancer: `http://localhost:8080`
- Instance 1: `http://localhost:8081`
- Instance 2: `http://localhost:8082`
- Instance 3: `http://localhost:8083`

### Verify the Global Limit

1. Create a client:

```powershell
curl -X POST "http://localhost:8080/clients" `
  -H "Content-Type: application/json" `
  -d '{"clientId":"multi-client","clientName":"Multi Client","requestsPerMinute":60,"burstCapacity":2,"enabled":true}'
```

2. Send requests through different instances or through the load balancer.
   The quota should still be shared because all instances use the same Redis
   token bucket:

```powershell
curl -X POST "http://localhost:8081/rate-limit/check" `
  -H "Content-Type: application/json" `
  -d '{"clientId":"multi-client","requestId":"req-1","timestamp":"2026-07-20T00:00:00Z"}'

curl -X POST "http://localhost:8082/rate-limit/check" `
  -H "Content-Type: application/json" `
  -d '{"clientId":"multi-client","requestId":"req-2","timestamp":"2026-07-20T00:00:01Z"}'

curl -X POST "http://localhost:8083/rate-limit/check" `
  -H "Content-Type: application/json" `
  -d '{"clientId":"multi-client","requestId":"req-3","timestamp":"2026-07-20T00:00:02Z"}'
```

The third request should be rejected if the burst capacity is `2`.

## Test

```powershell
.\mvnw.cmd test
```

## Infrastructure Endpoints

- Kafka UI: `http://localhost:8085`
- Redis Commander: `http://localhost:8086`
- Load balancer: `http://localhost:8080`
- Rate limiter instance 1: `http://localhost:8081`
- Rate limiter instance 2: `http://localhost:8082`
- Rate limiter instance 3: `http://localhost:8083`
- PostgreSQL: `localhost:5433`
- Redis: `localhost:6379`
- Kafka: `localhost:9092`
- Prometheus: `http://localhost:9090`
- Grafana: `http://localhost:3000` (default: `admin` / `admin`)

## Observability

- Prometheus scrape target: `http://localhost:8080/actuator/prometheus`
- Spring metrics endpoint: `http://localhost:8080/actuator/metrics`
- Pre-provisioned Grafana dashboard: `Rate Limiter Service`

Key custom metrics:

- `rate_limit_request_duration_seconds` (request latency)
- `rate_limit_redis_duration_seconds` (Redis Lua latency)
- `rate_limit_kafka_publish_duration_seconds` (Kafka publish duration)
- `rate_limit_requests_total{result="allowed|rejected"}` (success/reject rate)
- `rate_limit_redis_failures_total`
- `rate_limit_kafka_failures_total`

## Example Rate Limit Check

```powershell
curl -X POST "http://localhost:8080/rate-limit/check" `
  -H "Content-Type: application/json" `
  -d '{"clientId":"client-a","requestId":"req-1","timestamp":"2026-07-18T12:00:00Z"}'
```


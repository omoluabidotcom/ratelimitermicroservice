# Rate Limiter Service

A distributed rate-limiter service built with Spring Boot, Redis, Kafka, PostgreSQL, and Vaadin.
It enforces per-client quotas with a Redis-backed token bucket, publishes approved requests asynchronously,
exposes analytics endpoints, provides a dashboard UI, and includes observability plus horizontal-scaling support.

## What this project does

- Enforces API quotas with a **distributed Redis token bucket**
- Keeps rate-limit decisions **globally correct across multiple service instances**
- Publishes approved requests to Kafka **off the request thread**
- Persists and queries usage data from PostgreSQL
- Exposes analytics APIs and a Vaadin dashboard
- Provides Prometheus metrics and a pre-provisioned Grafana dashboard
- Falls back to a local emergency limiter if Redis becomes temporarily unavailable

## Tech stack

- **Java 17**
- **Spring Boot 3.5.6**
- **Spring Web / Validation / JPA / Kafka / Redis**
- **Redis 7** for distributed counters and Lua-based atomic token consumption
- **PostgreSQL 16** for persistence
- **Kafka 3.8** for async event streaming
- **Vaadin 24.8.8** for the dashboard
- **Micrometer + Prometheus + Grafana** for observability
- **Docker Compose + Nginx** for local multi-instance execution

## Design decisions

### 1. Redis is the source of truth for quota enforcement
Rate-limit state is stored in Redis, not in application memory. The core token-consumption logic runs inside a Lua script so refill + consume + remaining-token calculation happen atomically.

**Why:** this guarantees correctness across multiple service instances.

### 2. Application instances stay stateless for normal decisions
Each rate-limiter instance can be scaled horizontally because quota state lives in Redis. The application layer is mainly request processing, validation, event publishing, and metrics.

**Why:** horizontal scaling becomes simple and global limits remain consistent.

### 3. Kafka publishing is asynchronous
Approved requests are published asynchronously so the request thread is not blocked by Kafka I/O.

**Why:** keeps the hot path focused on the rate-limit decision and reduces end-to-end latency under load.

### 4. Redis fail-safe is explicit and bounded
If Redis starts failing repeatedly, a circuit breaker opens and the service temporarily falls back to an in-memory emergency token bucket with stricter limits.

**Why:** availability is preserved during Redis outages while preventing unlimited traffic.

### 5. Horizontal scaling is exercised through a load balancer
The Compose topology runs three service instances behind Nginx.

**Why:** this mirrors real production request distribution more closely than hitting one instance directly.

## Trade-offs

- **Redis single-node simplicity vs. full HA**  
  The current setup is simple and fast for development, but not yet a Redis Cluster or Sentinel topology.

- **Async Kafka publishing vs. strongest delivery guarantees**  
  The API responds without waiting for Kafka. That improves latency, but an event can still be lost if the JVM exits at the wrong moment.

- **Fail-safe availability vs. strict global accuracy during Redis outage**  
  Emergency local buckets preserve service availability, but while Redis is unavailable, those fallback decisions are local to each instance.

- **Dashboard + observability convenience vs. peak performance**  
  UI, metrics collection, and Kafka consumers add some runtime overhead. The optional `perf` profile reduces that overhead for load testing.

## Features

### Core APIs

| Area | Endpoint | Description |
|---|---|---|
| Client management | `POST /clients` | Create a client quota |
| Client management | `GET /clients` | List all clients |
| Client management | `GET /clients/{id}` | Get one client |
| Client management | `PUT /clients/{id}` | Update a client quota |
| Client management | `DELETE /clients/{id}` | Delete a client |
| Rate limiting | `POST /rate-limit/check` | Check/consume a token |
| Analytics | `GET /analytics/client/{id}` | Per-client analytics |
| Analytics | `GET /analytics/trends` | Trend data |
| Analytics | `GET /analytics/summary` | Aggregate summary |
| Dashboard | `GET /dashboard` | Vaadin UI |
| Health | `GET /actuator/health` | Service health |
| Metrics | `GET /actuator/metrics` | Spring metrics |
| Metrics | `GET /actuator/prometheus` | Prometheus scrape endpoint |

### Example rate-limit request

```cmd
curl.exe -X POST "http://localhost:8080/rate-limit/check" ^
  -H "Content-Type: application/json" ^
  -d "{\"clientId\":\"client-a\",\"requestId\":\"req-1\",\"timestamp\":\"2026-07-20T12:00:00Z\"}"
```

Example of successful response:

```json
{
  "allowed": true,
  "remainingTokens": 42,
  "retryAfter": 0
}
```

## Prerequisites

For local development outside containers:

- Java 17+
- Docker Desktop
- Maven Wrapper (`mvnw.cmd` is already included) or maven installed globally

## How to build

Run a full verification build:

```powershell
mvn clean verify
```

Build the application jar without running tests:

```powershell
mvn clean package -Dvaadin.productionMode=true -DskipTests
```

## How to run - run the full horizontally scaled stack

This starts PostgreSQL, Redis, Kafka, Prometheus, Grafana, three app instances, and the Nginx load balancer:

```powershell
docker compose up --build
```

Public endpoints in this mode:

- Load balancer: `http://localhost:8080`
- Dashboard: `http://localhost:8081/dashboard`
- Instance 1: `http://localhost:8081`
- Instance 2: `http://localhost:8082`
- Instance 3: `http://localhost:8083`
- Prometheus: `http://localhost:9090`
- Grafana: `http://localhost:3000`
- Kafka UI: `http://localhost:8085`
- Redis Commander: `http://localhost:8086`
```

## How to verify horizontal scaling

1. Create a client with a small burst capacity:

```cmd
curl -X POST "http://localhost:8080/clients" -H "Content-Type: application/json" -d "{\"clientId\":\"billing\",\"clientName\":\"billingName\",\"requestsPerMinute\":60,\"burstCapacity\":2,\"enabled\":true}"
```

2. Send requests to different instances:

```cmd

curl -X POST "http://localhost:8081/rate-limit/check" -H "Content-Type: application/json" -d "{\"clientId\":\"billing\",\"requestId\":\"req-1\",\"timestamp\":\"2026-07-20T00:00:00Z\"}"

curl -X POST "http://localhost:8082/rate-limit/check" -H "Content-Type: application/json" -d "{\"clientId\":\"billing\",\"requestId\":\"req-2\",\"timestamp\":\"2026-07-20T00:00:01Z\"}"

curl -X POST "http://localhost:8083/rate-limit/check" -H "Content-Type: application/json" -d "{\"clientId\":\"billing\",\"requestId\":\"req-3\",\"timestamp\":\"2026-07-20T00:00:02Z\"}"
```

Expected result: the third request is rejected because all three instances share the same Redis-backed quota state.

## How fail-safe works

The service uses a **two-stage protection model** when Redis is unhealthy.

### Normal path
1. Load client configuration
2. Check whether Redis is allowed by the circuit breaker
3. Execute the Redis Lua token-bucket script
4. Return the allow/reject decision
5. Publish approved requests asynchronously to Kafka

### When Redis starts failing
- Consecutive Redis failures are counted by `RedisCircuitBreaker`
- Once the configured threshold is reached, the circuit transitions to **OPEN**
- While OPEN, Redis calls are skipped temporarily
- The service falls back to `LocalEmergencyTokenBucketRateLimiter`

### Recovery behavior
- After the open duration elapses, the circuit moves to **HALF_OPEN**
- The next Redis attempt is allowed through
- If Redis succeeds, the circuit closes again
- If Redis fails again, the circuit reopens

### Default fail-safe settings

- `app.rate-limit.fail-safe.enabled=true`
- `app.rate-limit.fail-safe.emergency-requests-per-minute=10`
- `app.rate-limit.fail-safe.emergency-burst-capacity=5`
- `app.rate-limit.fail-safe.circuit-breaker-failure-threshold=3`
- `app.rate-limit.fail-safe.circuit-breaker-open-duration=10s`

### Important fail-safe implication
During a Redis outage, fallback decisions are made in local memory per service instance. That protects availability, but distributed global strictness depends on Redis being available.

## Observability

Prometheus and Grafana are included in the local stack.

### Observability endpoints

- Prometheus scrape endpoint: `http://localhost:8080/actuator/prometheus`
- Spring metrics endpoint: `http://localhost:8080/actuator/metrics`
- Health endpoint: `http://localhost:8080/actuator/health`
- Grafana: `http://localhost:3000` (`admin` / `admin`)

### Key custom metrics

- `rate_limit_request_duration_seconds` - request latency
- `rate_limit_redis_duration_seconds` - Redis Lua execution latency
- `rate_limit_kafka_publish_duration_seconds` - Kafka publish duration
- `rate_limit_requests_total{result="allowed|rejected"}` - allow/reject counters
- `rate_limit_redis_failures_total` - Redis failures
- `rate_limit_kafka_failures_total` - Kafka publish failures

## How to test

Run the automated test suite:

```powershell
mvn test
```

Run a full verification build:

```powershell
mvn clean verify
```

Useful test categories already covered in the project include:

- controller tests
- repository tests
- analytics and dashboard service tests
- Kafka publishing tests
- Redis token-bucket correctness tests
- concurrent-request tests
- multi-instance shared-state tests
- fail-safe and recovery tests

## Infrastructure endpoints

- Load balancer: `http://localhost:8080`
- Rate limiter instance 1: `http://localhost:8081`
- Rate limiter instance 2: `http://localhost:8082`
- Rate limiter instance 3: `http://localhost:8083`
- Dashboard: `http://localhost:8081/dashboard`
- PostgreSQL: `localhost:5433`
- Redis: `localhost:6379`
- Kafka: `localhost:9092`
- Prometheus: `http://localhost:9090`
- Grafana: `http://localhost:3000`
- Kafka UI: `http://localhost:8085`
- Redis Commander: `http://localhost:8086`

## Known limitations

- The local Compose environment uses **single-node** PostgreSQL, Redis, and Kafka; it is not a highly available production topology.
- Global strict quota enforcement depends on Redis being available; the emergency fail-safe limiter is intentionally local and conservative.
- Kafka publishing is asynchronous and optimized for latency, not strongest possible delivery guarantees.
- The dashboard and full observability stack add runtime overhead during aggressive performance tests.
- The project includes horizontal scaling in Compose.
- The target latency/throughput goals should be validated in an environment closer to production hardware and network conditions.

## Project goals recap

This service is intended to be:

- distributed
- horizontally scalable
- fault tolerant
- observable
- fast on the request path
- safe under concurrent load
- rate check response within few milliseconds

That is why the implementation centers on Redis atomicity, async event publishing, bounded fail-safe behavior, and a reproducible local multi-instance stack.


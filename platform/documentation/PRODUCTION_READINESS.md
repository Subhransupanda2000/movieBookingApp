# Capacity assumptions and production-readiness review

This document defines a measurable test plan. Values below are planning assumptions and candidate SLOs; they are not measured performance results. Update the evidence column only after running a representative load test and failure drill.

## Traffic model

| Input | Planning assumption | Calculation |
| --- | --- | --- |
| Concurrent authenticated sessions | 1,000,000 | Product design target; sessions may be idle. |
| Active fraction | 10% | 100,000 users are actively making requests. |
| Active request rate | 1 request per active user every 10 seconds | 100,000 / 10 = 10,000 platform RPS baseline. |
| Release-day peak multiplier | 5x | 10,000 x 5 = 50,000 platform RPS peak planning target. |
| Mean request service time for a concurrency example | 200 ms | Little's Law: 50,000 requests/s x 0.2 s = 10,000 in-flight requests. This is not the number of logged-in users or open TCP connections. |
| Request/response payload for network estimate | 1 KiB request + 4 KiB response | At 50,000 RPS: about 410 Mbps inbound and 1.64 Gbps outbound before TLS, headers, retries, replication, and protocol overhead. |

The RPS assumptions require validation with product analytics. A million logged-in sessions does not imply one million simultaneous requests. Active requests, persistent HTTP connections, and authenticated sessions are separate measures. The k6 browse profile makes four sequential gateway requests per iteration; at 12,500 iterations/s it would schedule about 50,000 HTTP requests/s if the generator sustains that rate without dropped iterations.

Booking traffic has a different cost profile from browsing because it locks seats, writes to PostgreSQL, calls inventory, and emits outbox events. Run its contested-seat scenario separately. Do not infer booking capacity from the read-only browse profile.

## Scaling calculations to complete from measurements

For each service, measure sustainable throughput per pod at the agreed latency and error thresholds. Then estimate:

```text
required replicas = ceil(peak service RPS / (measured sustainable pod RPS x target utilization))
```

Record each service's traffic share, pod RPS, CPU/memory, and p95/p99 in the benchmark report. The Helm chart's HPA maxima are guardrails, not throughput evidence. HPA uses resource metrics and needs a working metrics API; custom request-rate, queue-depth, or Kafka-lag scaling is not configured yet.

Current chart defaults set `DB_POOL_MAX=10`. The following are upper bounds per independently owned service database at each configured HPA maximum; they exclude migrations, administration, monitoring, and other clients:

| Service database | HPA max pods | Max connections from app pools |
| --- | ---: | ---: |
| auth | 12 | 120 |
| user | 10 | 100 |
| movie | 10 | 100 |
| theatre | 8 | 80 |
| showtime | 8 | 80 |
| inventory | 20 | 200 |
| booking | 20 | 200 |
| payment | 12 | 120 |
| notification | 10 | 100 |
| search | 12 | 120 |
| review | 10 | 100 |
| recommendation | 8 | 80 |

Each PostgreSQL service must have a safe connection budget above its own value with operational headroom. Use a pooler/read replicas where appropriate, cap HPA maxima to the database budget, and load-test lock waits and write throughput before raising either setting. API gateway and admin-service do not own a database.

Kafka partition count, broker count, retention, replication factor, consumer parallelism, and lag thresholds remain deployment-specific. The local Compose broker has replication factor one and is not HA. Production should use a multi-broker cluster with replication and partition counts selected from measured per-partition throughput and consumer work; monitor consumer lag with a Kafka exporter or equivalent (the current Spring metrics do not publish group lag).

## Candidate SLOs and release gates

| Measure | Candidate target | How to verify | Evidence |
| --- | --- | --- | --- |
| Public API availability | 99.9% per rolling 30 days, excluding planned maintenance | Black-box checks at ingress plus `up`/5xx metrics | Pending |
| Movie/search/show read latency | p95 <= 500 ms; p99 <= 1.5 s at target load | k6 `http_req_duration` by endpoint | Pending |
| Seat map latency | p95 <= 800 ms; p99 <= 1.5 s | k6 seat-map request and inventory/PostgreSQL metrics | Pending |
| Booking hold latency | p95 <= 1 s; p99 <= 2 s at target concurrency | k6 contention profile plus booking/inventory metrics | Pending |
| Unexpected HTTP failures | < 0.1% at steady target load; client 4xx and expected seat conflicts are reported separately | k6 checks and Prometheus 5xx ratio | Pending |
| Seat correctness | Zero duplicate or oversold seats | Successful admission count <= distinct seats; verify persisted seat state in a fresh show | Pending |
| Hold expiration | Expired seats become available within 30 s of TTL | Poll inventory map through the expiry window | Pending |
| Dependency recovery | Service returns healthy within 5 min after a transient dependency outage | Repeatable chaos drill and recovery timestamps | Pending |

These targets are proposals for the first production review. Product owners and operators should approve the SLOs before treating them as launch gates. The Prometheus alert file now warns on sustained 0.1% 5xx above one request/s, criticals above 5%, detects missing scrapes, and flags near-full Hikari pools and JVM heaps. Kafka lag and outbox backlog alerts need exporter/application metrics before they can be reliable.

## Test progression

1. Run browse smoke at 1-10 iterations/s and confirm all routes and the test data are healthy.
2. Run a 10-minute baseline, then increase iterations/s in steps (for example 25, 100, 250, 500) while keeping p95/p99 and errors within the candidate SLOs.
3. Run the release-day spike profile and observe both saturation and recovery. A valid run has zero `dropped_iterations`; generator CPU/network must have headroom.
4. Run seat contention against a fresh show with distinct test customer tokens. Record successful holds, expected conflicts, unexpected errors, database lock waits, and final seat states.
5. Repeat each load profile with one service, PostgreSQL, Kafka, and a notification consumer unavailable. Use the instructions in [`../chaos/README.md`](../chaos/README.md). Do not run fault injection on production.
6. Scale generator workers and target rates until the desired RPS is reached. One million VUs are not required to generate 50,000 RPS, and one million open connections requires a separate connection-capacity test.

## Current release blockers and known limits

- No load results exist yet. The Docker engine, Helm CLI, and a Kubernetes cluster were unavailable during implementation, so the Compose/Kubernetes workloads were not exercised end-to-end.
- Kubernetes relies on externally managed PostgreSQL, Kafka, Redis, Zipkin, ingress, metrics-server, image registry, and runtime Secrets. Their sizing, TLS, backup/restore, and failover have not been verified here.
- Redis backs gateway request rate limiting and the inventory two-second seat-map read cache. The gateway uses a token bucket per authenticated user or anonymous client IP (30 requests/second, burst 60 by default); HTTP 429 signals a depleted bucket. The gateway's Redis limiter fails open when Redis commands fail to protect API availability, so production ingress/WAF limits should remain active during Redis outages. Inventory cache failures bypass Redis after a per-process two-second cooldown and fall back to PostgreSQL; PostgreSQL remains authoritative for holds and confirmed seats. Cache reads are advisory and writes evict after commit. Track `inventory_seat_availability_cache_operations_total` by `result` for inventory hit/miss/error signals and gateway `http.server.requests` with status 429 for rejected requests. Configure `RATE_LIMIT_TRUSTED_PROXY_COUNT` from the real trusted proxy chain; never trust arbitrary client-supplied forwarding headers. Redis-backed sessions and movie/show caches are not implemented.
- Payment currently uses a sandbox outcome and does not contact a real payment provider. Payment-network timeout, webhook signature behavior against a provider, refunds, and reconciliation require provider integration and dedicated tests before taking real payments.
- Notification delivery is a mock log operation; email/SMS provider retries and deliverability are not proven.
- Centralized logs, alert routing, Kafka consumer-lag metrics, outbox backlog metrics, database exporter metrics, and a tested restore procedure still need operations integration.
- The Kubernetes chart contains a PodDisruptionBudget and optional NetworkPolicy, but the selected CNI, ingress controller, metrics-server, runtime Secrets, and external URLs must be validated in the target cluster.

Do not state that the platform handles one million concurrent users until the staged distributed load test passes, bottlenecks are measured, and database/Kafka/network capacity is sized from those measurements.

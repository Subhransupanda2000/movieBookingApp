# Failure drills

Run these drills only against a disposable local or staging environment. They deliberately stop dependencies. The Compose drill script supports `-WhatIf`, requires confirmation by default, and always attempts to restart the selected service after the timed outage.

## Repeatable Compose outage drills

From `platform/`, first start the stack and wait until the services are healthy. Preview a drill with:

```powershell
./chaos/Invoke-ComposeFailureDrill.ps1 -Scenario kafka-outage -WhatIf
```

Run a confirmed drill for 30 seconds:

```powershell
./chaos/Invoke-ComposeFailureDrill.ps1 -Scenario booking-database-outage -DurationSeconds 30 -Confirm
```

Supported scenarios are `gateway-outage`, `search-outage`, `kafka-outage`, `redis-outage`, `booking-database-outage`, and `notification-consumer-pause`. Observe API errors and health, outbox retry behavior, notification delay, and recovery after the service is restored. Kafka consumer lag can be inspected with:

```powershell
docker compose exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --all-groups --describe
```

For a controlled booking Hikari pool limit, use the override only on the disposable stack:

```powershell
docker compose -f docker-compose.yml -f chaos/compose.booking-pool-limit.yml up -d --force-recreate booking-service
k6 run --env "API_TOKEN=$env:API_TOKEN" --env CONTENTION_VUS=200 load-tests/booking-contention.js
docker compose up -d --force-recreate booking-service
```

The final command restores the normal Compose environment. Verify that pending Hikari connections return to zero and that the booking service becomes healthy.

## Kubernetes pod termination

In a disposable namespace, delete one gateway pod and watch its Deployment replace it:

```bash
pod=$(kubectl -n movie-booking get pods -l app.kubernetes.io/name=api-gateway -o jsonpath='{.items[0].metadata.name}')
kubectl -n movie-booking delete pod "$pod"
kubectl -n movie-booking rollout status deployment/movie-booking-api-gateway
```

Run the browse k6 scenario during the deletion and check availability, p95/p99, and the replacement pod's readiness. Do not run disruption drills against production.

## Scenario coverage and current limits

| Failure | Injection | Expected behavior / evidence |
| --- | --- | --- |
| Gateway or search service stops | Compose outage drill | Gateway returns an error only for affected routes; unrelated movie routes continue. Restart restores service discovery. |
| Kafka stops | Compose outage drill | Business state and outbox rows remain durable in PostgreSQL while Kafka delivery retries. After Kafka returns, events drain and duplicate-safe consumers continue. |
| Booking PostgreSQL stops | Compose outage drill | Booking operations fail closed; no success response is returned without a persisted booking. Restoring PostgreSQL returns health and traffic. |
| Notification consumer pauses | Stop `notification-service` | Kafka lag grows while the consumer is down and drains after restart; notification event IDs remain deduplicated. |
| Booking pool exhaustion | Compose override sets `DB_POOL_MAX=1`; run booking load | Pending pool connections rise and request latency/errors are visible; normal pool settings recover after recreation. |
| Kubernetes pod termination | Delete one replica | Deployment creates a replacement and Services route to ready replicas. |
| Duplicate event | Existing notification consumer uses an event-ID uniqueness key | Unit coverage verifies the insert is idempotent; broker replay needs a disposable topic/event fixture before automating a live drill. |
| Network delay / packet loss | Not bundled | Use a staging-only network fault tool or service mesh after selecting the cluster CNI; no latency result is claimed here. |
| Redis outage | Stop `redis` with the Compose drill | Seat map reads bypass the optional cache and fall back to PostgreSQL. Gateway rate limiting fails open so API routes remain available but temporary request caps are not enforced; retain ingress/WAF limits for this condition. Hold and booking correctness remains controlled by PostgreSQL. |
| Payment-provider timeout | Not applicable yet | Payment currently uses a synchronous sandbox outcome and has no network provider to delay. Add a WireMock/provider fault drill with the real adapter. |

PostgreSQL, Kafka, Redis, network, and payment-provider chaos should be run only after the relevant dependency is provisioned in the test environment. The current scripts do not alter data volumes or delete database records.

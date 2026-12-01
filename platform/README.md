# Screenhouse Java platform (implementation in progress)

Java 17 and Spring Boot 3 multi-module workspace. It currently contains the Spring Cloud Gateway, authentication, user profile, movie catalogue, theatre management, showtime, seat inventory, booking, payment, notification, search, review/rating, and admin services. Stateful services own their PostgreSQL databases and Flyway schemas; admin-service delegates catalogue writes and has no database of its own.

## Run the complete platform in containers

From `platform/`, build the 14 Spring Boot images and start the services, PostgreSQL databases, Kafka, the optional Redis seat-map cache, and monitoring stack:

```sh
docker compose up --build -d
docker compose ps
```

The API is available through the gateway at `http://localhost:8080`. Service ports 8081–8093 and PostgreSQL ports 5433–5444 are also bound to loopback for local debugging; the management ports 9180–9193 stay inside the Compose network. Follow logs with `docker compose logs -f api-gateway`, and stop the stack with `docker compose down` (named database and monitoring volumes remain intact).

Images use the shared multi-stage [Dockerfile](Dockerfile): Maven packages one selected module and its reactor dependencies, and the runtime stage runs the executable Spring Boot jar as a non-root user. Compose waits for database, Kafka, and dependent service health checks before starting callers.

For Kubernetes deployment through Helm, external secret setup, ingress, autoscaling, and Prometheus pod discovery, see the [Kubernetes deployment guide](kubernetes/README.md).

Prometheus scrapes each service's `/actuator/prometheus` endpoint by Compose DNS on management ports 9180–9193. Grafana is at `http://localhost:3000` (local defaults `admin` / `admin`); Zipkin is at `http://localhost:9411`. Monitoring UI ports are bound to loopback, and Grafana's default credentials are for local development only. If running services directly on the host instead of Compose, change Prometheus targets to the host's management ports and keep management endpoints on a private network.

The gateway applies a shared Redis token bucket of 30 requests per second with a burst capacity of 60 per authenticated user or anonymous client IP; rejected requests return `429`. Tune `GATEWAY_RATE_LIMIT_REPLENISH_RATE` and `GATEWAY_RATE_LIMIT_BURST_CAPACITY` from measured traffic. Local Compose uses the direct socket peer. In deployments behind a proxy, configure `RATE_LIMIT_TRUSTED_PROXY_COUNT` to the trusted proxy chain length and ensure the edge overwrites/appends the forwarding header safely.

Performance profiles are in [load-tests/README.md](load-tests/README.md), repeatable local dependency outage drills are in [chaos/README.md](chaos/README.md), and planning assumptions/release gates are in [documentation/PRODUCTION_READINESS.md](documentation/PRODUCTION_READINESS.md). Their thresholds are proposed targets; no capacity result is claimed until a representative load test has run.

The repository GitHub Actions workflow runs Maven verification, Compose/Prometheus/Helm validation, and JavaScript/PowerShell syntax checks, then builds all service images without publishing them. Registry publishing and cluster deployment remain environment-specific release steps.

Micrometer publishes HTTP, JVM, Hikari, and Kafka metrics. Brave tracing exports sampled HTTP and Kafka observations to Zipkin, and trace/span IDs are added to application log correlation fields. The default trace sampling rate is 10%; set `TRACING_SAMPLING_PROBABILITY=1.0` for local trace walkthroughs, then use a lower rate sized for production traffic. Grafana provisions a service overview dashboard, and Prometheus evaluates starter alerts for 5xx rate, p95 latency, and pending database connections. Alert notification routing and centralized log storage are not configured yet.

## Run the services

The auth, movie, booking, payment, review, and recommendation modules depend on the shared eventing library. Install it once from `platform/` before starting services individually:

```sh
mvn -pl eventing -am -DskipTests install
```

Then, in separate terminals from `platform/`:

```sh
mvn -pl auth-service spring-boot:run
mvn -pl user-service spring-boot:run
mvn -pl api-gateway spring-boot:run
mvn -pl movie-service spring-boot:run
mvn -pl search-service spring-boot:run
mvn -pl theatre-service spring-boot:run
mvn -pl showtime-service spring-boot:run
mvn -pl inventory-service spring-boot:run
mvn -pl booking-service spring-boot:run
mvn -pl payment-service spring-boot:run
mvn -pl notification-service spring-boot:run
mvn -pl admin-service spring-boot:run
mvn -pl review-service spring-boot:run
mvn -pl recommendation-service spring-boot:run
```

The auth service listens on port 8081, movie on 8082, theatre on 8083, showtime on 8084, inventory on 8085, booking on 8086, payment on 8087, notification on 8088, search on 8089, admin on 8090, user on 8091, review on 8092, recommendation on 8093, and gateway on 8080. PostgreSQL host ports are 5433–5444; Kafka is available at `localhost:29092`.

## Authentication API

All requests go through the gateway at `http://localhost:8080`.

```http
POST /api/v1/auth/register
Content-Type: application/json
```

```json
{"name":"Alex Morgan","email":"alex@example.com","phone":"+14155550123","password":"a-long-password"}
```

Registration returns `201`; login and refresh return `200`. Login body is `{ "email": "alex@example.com", "password": "a-long-password" }`. Refresh and logout accept `{ "refreshToken": "..." }`; logout returns `204`. Invalid input returns `400`, duplicate email `409`, and invalid credentials/tokens `401`.

## Catalogue APIs

- `GET /api/v1/movies?q=dune&genre=Sci-fi&language=English&page=0&size=20` — published movie search, maximum page size 100.
- `GET /api/v1/movies/{movieId}` — movie detail.
- `GET /api/v1/search/movies?q=dune&genre=Sci-fi&language=English&page=0&size=20` — full-text search over the search service's event-driven PostgreSQL read model. The index converges asynchronously; movie details remain owned by movie-service.
- `POST /internal/movies` and `PUT /internal/movies/{movieId}` — catalogue writes for trusted admin-service traffic only. These direct movie-service paths are not routed by the public gateway and require `X-Service-Token` matching `MOVIE_ADMIN_TOKEN`. Create bodies include a caller-generated `movieId`, making safe retries possible; writes validate metadata and atomically append a versioned catalogue event.
- `POST /api/v1/admin/movies` and `PUT /api/v1/admin/movies/{movieId}` — admin-facing catalogue management through the gateway. Requires a JWT carrying `ROLE_ADMIN`; admin-service forwards writes to movie-service with its internal service token. Public registration only creates `CUSTOMER` accounts; administrator provisioning is operator-controlled.
- `GET /api/v1/users/me` — retrieve the authenticated user's profile. `PUT /api/v1/users/me` updates `{ "name": "Alex Morgan", "phone": "+14155550123", "expectedVersion": 0 }`; stale versions return `409`. Email and credentials remain owned by auth-service; the user service stores profile fields only. Registration events populate profiles asynchronously, with token-based provisioning as a recovery path.
- `POST /api/v1/reviews` — authenticated users submit `{ "movieId": "...", "rating": 1, "title": "...", "body": "..." }`. One review per user/movie is enforced by a database unique constraint; duplicate identical submissions are idempotent. New and edited reviews enter `PENDING` moderation.
- `GET /api/v1/reviews/movies/{movieId}` and `/summary` — public published reviews and average/count summary.
- `GET /api/v1/reviews/moderation/pending` and `PUT /api/v1/reviews/{reviewId}/moderation` — administrator-only queue and publish/hide decisions. Review changes are written to the transactional outbox for downstream recommendation projections.
- `GET /api/v1/recommendations/trending?limit=20` — public trending list from the local movie/review projections.
- `GET /api/v1/recommendations/me?limit=20` — authenticated personalized list; uses explicit view/favorite signals and the user's published reviews to build a genre affinity score.
- `POST /api/v1/recommendations/interactions` — authenticated signal capture. Send `Idempotency-Key` and `{ "movieId": "...", "signalType": "VIEW|FAVORITE|DISMISS" }`; exact retries return the original interaction and key reuse with a different payload returns `409`.

Recommendation is a deterministic baseline heuristic with explainable reasons, not a trained machine-learning model. Its PostgreSQL read model consumes versioned movie and review events from Kafka; a cold projection can return empty lists until those events are replayed. User signals are stored locally with a database uniqueness constraint and transactionally emitted through an outbox.

Example admin create request (send through the gateway with an access token provisioned with `ROLE_ADMIN`):

```http
POST /api/v1/admin/movies
Authorization: Bearer <admin-access-token>
Content-Type: application/json
```

```json
{"movieId":"10000000-0000-0000-0000-000000000005","title":"Example","description":"A film description","language":"English","genre":"Drama","durationMinutes":120,"rating":8.0,"releaseDate":"2026-12-01","posterUrl":null,"status":"DRAFT"}
```
- `GET /api/v1/theatres?city=New%20York` and `GET /api/v1/theatres/{theatreId}` — active theatres.
- `GET /api/v1/theatres/{theatreId}/screens` — screens and formats.
- `GET /api/v1/theatres/{theatreId}/screens/{screenId}/seats` — physical seat layout. Per-show status and holds will belong to the inventory service.
- `GET /api/v1/shows?movieId={uuid}&screenId={uuid}&from=2026-11-30T00:00:00Z&to=2026-12-07T00:00:00Z` — scheduled shows in a maximum 31-day window.
- `GET /api/v1/shows/{showId}` — showtime detail.
- `GET /api/v1/shows/{showId}/seats` — live per-show seat status and price from inventory.
- `POST /api/v1/inventory/holds` — reserve 1–8 seats for the authenticated customer. Supply an `Idempotency-Key` header and body `{ "showId": "50000000-0000-0000-0000-000000000001", "seatIds": ["40000000-0000-0000-0000-000000000001"] }`. Successful creation returns `201` with a five-minute hold and total price; repeating the same key and payload returns the original hold.
- `POST /api/v1/bookings/hold` — create an idempotent booking intent and have booking request an inventory hold. It returns `PENDING_PAYMENT` until payment integration completes.
- `GET /api/v1/bookings/{bookingId}` — retrieve a booking owned by the authenticated customer.
- `POST /api/v1/payments/initiate` — create one payment attempt for the authenticated customer's pending booking. Body `{ "bookingId": "..." }`, with `Idempotency-Key` header.
- `GET /api/v1/payments/{paymentId}` — retrieve a payment owned by the authenticated customer.
- `POST /api/v1/payments/webhook` — provider callback; requires `X-Provider-Signature: sha256=<hex HMAC-SHA256 of raw body>`.

Booking creation stores a durable `CREATING` record before contacting inventory. It uses the booking UUID as the inventory idempotency key, so a retry after a timeout can recover the same hold. After the hold succeeds, booking stores the returned seat prices and transitions to `PENDING_PAYMENT`. Payment success/failure callbacks are currently internal endpoints requiring `BOOKING_INTERNAL_TOKEN`; success confirms the inventory hold before marking the booking confirmed. A late payment after hold expiry returns a reconciliation error rather than pretending the booking succeeded.

Example booking request:

```http
POST /api/v1/bookings/hold
Authorization: Bearer <access-token>
Idempotency-Key: checkout-2026-11-30-001
Content-Type: application/json
```

```json
{"showId":"50000000-0000-0000-0000-000000000001","seatIds":["40000000-0000-0000-0000-000000000001"]}
```

The payment module ships with a sandbox provider, configured by `PAYMENT_SANDBOX_OUTCOME=SUCCEEDED|FAILED|PROCESSING`; it never collects card numbers or makes real charges. Replace the adapter with a real provider integration before accepting payments. Payment records are idempotent per user and booking, and booking callbacks are retried from a durable notification queue. If a provider reports success after the seat hold expires, the payment enters `RECONCILIATION_REQUIRED`; a refund/reconciliation workflow remains to be implemented. Booking and payment state transitions now write Kafka events through a transactional outbox. Outbox delivery is at least once; downstream consumers must deduplicate by `eventId`. The notification service records booking confirmations, cancellations, and failed payments in its own database and logs a mock delivery; configure a real email/SMS provider before user delivery. Internal tokens and all checked-in database credentials are local-development defaults; replace them in deployment.

Booking/payment services confirm or release holds through inventory's internal endpoints using `X-Service-Token`; those endpoints are intentionally not routed by the public gateway. The hold TTL and internal token are configurable with `INVENTORY_HOLD_TTL` and `INVENTORY_INTERNAL_TOKEN`. PostgreSQL row locks, a `(show_id, seat_id)` unique constraint, and a durable idempotency key protect seat ownership. The expiry worker releases expired holds in batches. Redis backs a short-lived seat availability read cache only; cache entries are evicted after committed hold changes, and Redis failure falls back to PostgreSQL. After a connection failure, each inventory process bypasses Redis for two seconds to avoid repeating cache timeouts. A concurrent cache fill can leave an advisory seat map stale for up to its two-second TTL, so every hold is revalidated in a PostgreSQL transaction.

Movie, theatre, screen, seat, and showtime sample rows are loaded by Flyway migrations. Read APIs are public through the gateway; account and booking routes require tokens as defined by the gateway security policy.

Refresh tokens are opaque random values. Only SHA-256 hashes are persisted, refresh rotates the token under a database row lock, and logout revokes it. Access tokens are short-lived HS256 JWTs. Set the same `JWT_SECRET_BASE64` (at least 32 random bytes, Base64 encoded) for gateway and auth service in any non-local environment. The checked-in fallback secret and database password are for local development only; do not deploy them.

Database schema is managed by Flyway. Hibernate validates the schema rather than creating or mutating it. Each service owns its PostgreSQL database, including notification and search; no other service should connect to another service's database. Movie catalogue snapshots are published through the movie service outbox on initial migration, and later catalogue changes use the same `movie-catalogue-updated` contract. Search is an eventually consistent projection. Kafka is available locally at `localhost:29092`; service containers should use `kafka:9092`. Set `KAFKA_TOPIC_REPLICATION_FACTOR=3` in a production Kafka cluster with at least three brokers (the local single-broker profile defaults to one replica).

The search projection uses PostgreSQL full-text search with a GIN index for this initial deployment. It consumes the `movie-catalogue-updated` topic, stores no foreign keys into the movie database, and applies events only when their aggregate version is newer than the indexed version. This keeps duplicate and out-of-order delivery safe. For much larger catalogues or advanced typo tolerance, move the projection storage to OpenSearch while preserving the same event contract.

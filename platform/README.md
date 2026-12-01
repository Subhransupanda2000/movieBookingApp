# Screenhouse Java platform (implementation in progress)

Java 17 and Spring Boot 3 multi-module workspace. It currently contains the Spring Cloud Gateway, authentication, movie catalogue, theatre management, showtime, seat inventory, booking, and payment services. Each service is a separate deployable Maven module with an owned PostgreSQL database and Flyway schema.

## Start the auth database

From `platform/`, start the local PostgreSQL databases and Kafka broker:

```sh
docker compose up -d auth-postgres movie-postgres theatre-postgres showtime-postgres inventory-postgres booking-postgres payment-postgres notification-postgres search-postgres kafka
```

## Run the services

The booking and payment modules depend on the shared eventing library. Install it once from `platform/` before starting services individually:

```sh
mvn -pl eventing -am -DskipTests install
```

Then, in separate terminals from `platform/`:

```sh
mvn -pl auth-service spring-boot:run
mvn -pl api-gateway spring-boot:run
mvn -pl movie-service spring-boot:run
mvn -pl search-service spring-boot:run
mvn -pl theatre-service spring-boot:run
mvn -pl showtime-service spring-boot:run
mvn -pl inventory-service spring-boot:run
mvn -pl booking-service spring-boot:run
mvn -pl payment-service spring-boot:run
mvn -pl notification-service spring-boot:run
```

The auth service listens on port 8081, movie on 8082, theatre on 8083, showtime on 8084, inventory on 8085, booking on 8086, payment on 8087, notification on 8088, search on 8089, and gateway on 8080. PostgreSQL host ports are 5433–5441; Kafka is available at `localhost:29092`.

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

Booking/payment services confirm or release holds through inventory's internal endpoints using `X-Service-Token`; those endpoints are intentionally not routed by the public gateway. The hold TTL and internal token are configurable with `INVENTORY_HOLD_TTL` and `INVENTORY_INTERNAL_TOKEN`. PostgreSQL row locks, a `(show_id, seat_id)` unique constraint, and a durable idempotency key protect seat ownership. The expiry worker releases expired holds in batches. Redis is not yet used for correctness or availability reads.

Movie, theatre, screen, seat, and showtime sample rows are loaded by Flyway migrations. Read APIs are public through the gateway; account and booking routes require tokens as defined by the gateway security policy.

Refresh tokens are opaque random values. Only SHA-256 hashes are persisted, refresh rotates the token under a database row lock, and logout revokes it. Access tokens are short-lived HS256 JWTs. Set the same `JWT_SECRET_BASE64` (at least 32 random bytes, Base64 encoded) for gateway and auth service in any non-local environment. The checked-in fallback secret and database password are for local development only; do not deploy them.

Database schema is managed by Flyway. Hibernate validates the schema rather than creating or mutating it. Each service owns its PostgreSQL database, including notification and search; no other service should connect to another service's database. Movie catalogue snapshots are published through the movie service outbox on initial migration, and later catalogue changes use the same `movie-catalogue-updated` contract. Search is an eventually consistent projection. Kafka is available locally at `localhost:29092`; service containers should use `kafka:9092`. Set `KAFKA_TOPIC_REPLICATION_FACTOR=3` in a production Kafka cluster with at least three brokers (the local single-broker profile defaults to one replica).

The search projection uses PostgreSQL full-text search with a GIN index for this initial deployment. It consumes the `movie-catalogue-updated` topic, stores no foreign keys into the movie database, and applies events only when their aggregate version is newer than the indexed version. This keeps duplicate and out-of-order delivery safe. For much larger catalogues or advanced typo tolerance, move the projection storage to OpenSearch while preserving the same event contract.

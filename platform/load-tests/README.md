# Load and stress profiles

These k6 scripts characterize the current API; they do not claim a measured capacity. Run them against an isolated environment with production-like database and Kafka sizing. The seeded development show has 40 inventory seats. `booking-contention.js` defaults to those seats and requires an access token. Supply a dedicated test show and its exact seat UUID list for a 100-seat contention run.

## Browse baseline

`browse.js` runs a public read journey against the seeded movie and show: movie catalogue, movie search, show list, and seat map. One iteration makes four sequential HTTP requests. The arrival-rate option is **iterations per second**, so 50 iterations per second means roughly 200 HTTP requests per second for this script.

```powershell
k6 run --env "BASE_URL=http://localhost:8080" `
  --env TARGET_ITERATIONS_PER_SECOND=50 `
  --env PREALLOCATED_VUS=100 `
  --env MAX_VUS=500 `
  --summary-export=load-tests/results/browse.json `
  load-tests/browse.js
```

The script has provisional thresholds for request error rate, p95/p99 latency, journey success, and dropped iterations. A dropped iteration means the generator could not sustain the requested arrival rate; such a run is not valid evidence of server capacity.

## Contested-seat run

Create or use a dedicated test customer and a short-lived JWT. A single `API_TOKEN` is useful for testing the inventory race but makes every request the same user. For distinct customers, create a private JSON file containing one raw JWT per VU, for example `load-tests/private/customer-tokens.json`, and pass it as `API_TOKENS_FILE`. The script requires at least as many token entries as `CONTENTION_VUS` when a token file is used. Private token files are ignored by Git.

```powershell
k6 run --env "BASE_URL=http://localhost:8080" `
  --env "API_TOKEN=$env:API_TOKEN" `
  --env CONTENTION_VUS=1000 `
  --env SHOW_ID=50000000-0000-0000-0000-000000000001 `
  --summary-export=load-tests/results/seat-rush.json `
  load-tests/booking-contention.js
```

Each VU issues one booking request and one seat from the configured set. HTTP `409` is an expected seat conflict. The run fails if successful booking admissions exceed the number of distinct configured seats, if any other response occurs, or if the post-run seat map has duplicate/missing rows for the selected seats. Use a fresh show or wait for holds to expire before repeating the run.

For a 100-seat show, pass a comma-separated `SEAT_IDS` value containing those 100 IDs and set the matching `SHOW_ID`. The current seed contains only 40 seats for show `50000000-0000-0000-0000-000000000001`; increasing the VU count does not create more inventory.

## Spike and recovery

`spike.js` ramps from a baseline, spikes, returns to baseline, and holds a recovery/soak window. The rates are browse iterations per second, not sessions, requests per second, or TCP connections.

```powershell
k6 run --env "BASE_URL=http://localhost:8080" `
  --env BASELINE_ITERATIONS_PER_SECOND=25 `
  --env PEAK_ITERATIONS_PER_SECOND=100 `
  --env PREALLOCATED_VUS=250 `
  --env MAX_VUS=1500 `
  --summary-export=load-tests/results/spike.json `
  load-tests/spike.js
```

The default peak is 100 iterations/second, or about 400 gateway requests/second for the four-call journey. Increasing that rate increases required generator VUs and downstream DB/Kafka work. For the 1M-session design target, use multiple load-generator workers on separate machines or a distributed runner, calibrate each generator first, and raise the arrival rate in measured stages. Do not start one million threads on a single host. At every stage, record k6 RPS, p50/p95/p99, error rate, `dropped_iterations`, service CPU/memory, Hikari active/pending connections, PostgreSQL throughput/locks, Kafka lag, and booking outcomes.

Thresholds in scripts are acceptance targets only. No k6 load has been executed for this repository, and no throughput/latency number here represents a test result.

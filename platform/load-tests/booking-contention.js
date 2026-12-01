import http from "k6/http";
import { check } from "k6";
import { Counter } from "k6/metrics";
import { SharedArray } from "k6/data";

const BASE_URL = (__ENV.BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const SHOW_ID = __ENV.SHOW_ID || "50000000-0000-0000-0000-000000000001";
const VUS = Number(__ENV.CONTENTION_VUS || 200);
const RUN_ID = __ENV.RUN_ID || `${Date.now()}`;
const API_TOKEN = __ENV.API_TOKEN || "";
const SEAT_IDS = __ENV.SEAT_IDS
  ? __ENV.SEAT_IDS.split(",").map((id) => id.trim()).filter(Boolean)
  : Array.from({ length: 40 }, (_, index) =>
      `40000000-0000-0000-0000-${String(index + 1).padStart(12, "0")}`,
    );

const tokenPool = __ENV.API_TOKENS_FILE
  ? new SharedArray("customer access tokens", () => JSON.parse(open(__ENV.API_TOKENS_FILE)))
  : null;

if (SEAT_IDS.length === 0) throw new Error("SEAT_IDS must contain at least one seat UUID");
if (!API_TOKEN && !tokenPool) throw new Error("Set API_TOKEN or API_TOKENS_FILE");
if (tokenPool && tokenPool.length < VUS) {
  throw new Error(`API_TOKENS_FILE has ${tokenPool.length} tokens; CONTENTION_VUS=${VUS} needs at least one per VU`);
}

const accepted = new Counter("booking_accepted");
const conflicts = new Counter("booking_conflict");
const unexpected = new Counter("booking_unexpected_outcome");

export const options = {
  scenarios: {
    same_show_seat_rush: {
      executor: "per-vu-iterations",
      vus: VUS,
      iterations: 1,
      maxDuration: "10m",
      gracefulStop: "30s",
    },
  },
  thresholds: {
    booking_accepted: [`count<=${SEAT_IDS.length}`],
    booking_unexpected_outcome: ["count<1"],
    checks: ["rate>0.99"],
    http_req_duration: ["p(95)<1500", "p(99)<3000"],
  },
};

function accessToken() {
  return tokenPool ? tokenPool[(__VU - 1) % tokenPool.length] : API_TOKEN;
}

export default function () {
  const seatId = SEAT_IDS[(__VU - 1) % SEAT_IDS.length];
  const response = http.post(
    `${BASE_URL}/api/v1/bookings/hold`,
    JSON.stringify({ showId: SHOW_ID, seatIds: [seatId] }),
    {
      headers: {
        Authorization: `Bearer ${accessToken()}`,
        "Content-Type": "application/json",
        "Idempotency-Key": `seat-rush-${RUN_ID}-${__VU}-${__ITER}`,
      },
      tags: { journey: "same-show-seat-rush" },
    },
  );

  if (response.status === 201 || response.status === 202) accepted.add(1);
  else if (response.status === 409) conflicts.add(1);
  else unexpected.add(1);

  check(response, {
    "booking accepted or rejected as a seat conflict": (r) =>
      r.status === 201 || r.status === 202 || r.status === 409,
  });
}

export function teardown() {
  const response = http.get(`${BASE_URL}/api/v1/shows/${SHOW_ID}/seats`, {
    headers: { Accept: "application/json" },
    tags: { endpoint: "post-contention-seat-map" },
  });
  const rows = response.status === 200 ? response.json() : [];
  const seatCounts = new Map();
  if (Array.isArray(rows)) {
    for (const row of rows) seatCounts.set(row.seatId, (seatCounts.get(row.seatId) || 0) + 1);
  }
  check(response, {
    "seat map remains available after the rush": (r) => r.status === 200 && Array.isArray(rows),
    "each configured seat has exactly one inventory row": () =>
      Array.isArray(rows) && SEAT_IDS.every((seatId) => seatCounts.get(seatId) === 1),
  });
}

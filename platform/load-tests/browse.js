import http from "k6/http";
import { check } from "k6";
import { Rate, Trend } from "k6/metrics";

const BASE_URL = (__ENV.BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const MOVIE_ID = __ENV.MOVIE_ID || "10000000-0000-0000-0000-000000000001";
const SHOW_ID = __ENV.SHOW_ID || "50000000-0000-0000-0000-000000000001";
const TARGET_RATE = Number(__ENV.TARGET_ITERATIONS_PER_SECOND || 50);
const PREALLOCATED_VUS = Number(__ENV.PREALLOCATED_VUS || 100);
const MAX_VUS = Number(__ENV.MAX_VUS || 500);

const browseSuccess = new Rate("browse_journey_success");
const browseDuration = new Trend("browse_journey_duration", true);

export const options = {
  scenarios: {
    catalogue_and_show_browse: {
      executor: "ramping-arrival-rate",
      timeUnit: "1s",
      startRate: 1,
      preAllocatedVUs: PREALLOCATED_VUS,
      maxVUs: MAX_VUS,
      stages: [
        { duration: __ENV.RAMP_DURATION || "2m", target: TARGET_RATE },
        { duration: __ENV.HOLD_DURATION || "10m", target: TARGET_RATE },
        { duration: __ENV.COOLDOWN_DURATION || "1m", target: 0 },
      ],
      gracefulStop: "30s",
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.01"],
    http_req_duration: ["p(95)<800", "p(99)<1500"],
    browse_journey_success: ["rate>0.99"],
    browse_journey_duration: ["p(95)<3000", "p(99)<6000"],
    dropped_iterations: ["count<1"],
  },
};

function isJsonResponse(response) {
  if (response.status !== 200) return false;
  try {
    return response.json() !== null;
  } catch (_) {
    return false;
  }
}

function requestAndCheck(name, path, validate) {
  const response = http.get(`${BASE_URL}${path}`, {
    headers: { Accept: "application/json" },
    tags: { endpoint: name },
  });
  const passed = check(response, { [`${name} response is valid`]: validate });
  browseSuccess.add(passed, { endpoint: name });
  return response;
}

export function browseJourney() {
  const startedAt = Date.now();
  const movies = requestAndCheck("movie-list", "/api/v1/movies?size=20", (r) =>
    r.status === 200 && Array.isArray(r.json("items")),
  );
  requestAndCheck("movie-search", "/api/v1/search/movies?q=dune&size=20", (r) =>
    r.status === 200 && Array.isArray(r.json("items")),
  );
  requestAndCheck("show-list", `/api/v1/shows?movieId=${MOVIE_ID}`, (r) =>
    r.status === 200 && Array.isArray(r.json()),
  );
  requestAndCheck(`seat-map`, `/api/v1/shows/${SHOW_ID}/seats`, (r) =>
    r.status === 200 && Array.isArray(r.json()),
  );
  browseDuration.add(Date.now() - startedAt);
  return movies;
}

export default function () {
  browseJourney();
}

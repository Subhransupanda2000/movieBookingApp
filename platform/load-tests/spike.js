import { browseJourney } from "./browse.js";

const BASELINE_RATE = Number(__ENV.BASELINE_ITERATIONS_PER_SECOND || 25);
const PEAK_RATE = Number(__ENV.PEAK_ITERATIONS_PER_SECOND || 100);

export const options = {
  scenarios: {
    browse_spike_and_recovery: {
      executor: "ramping-arrival-rate",
      timeUnit: "1s",
      startRate: 1,
      preAllocatedVUs: Number(__ENV.PREALLOCATED_VUS || 250),
      maxVUs: Number(__ENV.MAX_VUS || 1500),
      stages: [
        { duration: "1m", target: BASELINE_RATE },
        { duration: "3m", target: BASELINE_RATE },
        { duration: "30s", target: PEAK_RATE },
        { duration: "2m", target: PEAK_RATE },
        { duration: "30s", target: BASELINE_RATE },
        { duration: "5m", target: BASELINE_RATE },
        { duration: "1m", target: 0 },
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

export default function () {
  browseJourney();
}

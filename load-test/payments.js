// Load test for POST /payments. Run with Docker, no install needed:
//   docker run --rm -i -v "$PWD/load-test:/scripts" grafana/k6 run /scripts/payments.js
//
// 3,000 payments at 50/s (60s). Every 10th payment is sent twice at the same moment with
// the same idempotency key, as a client retrying too early would. So 3,300 requests, and
// still exactly 3,000 payments.
import http from 'k6/http';
import { check } from 'k6';
import exec from 'k6/execution';
import { uuidv4 } from 'https://jslib.k6.io/k6-utils/1.4.0/index.js';

const BASE_URL = __ENV.BASE_URL || 'http://host.docker.internal:8080';
const PAYMENTS = Number(__ENV.PAYMENTS || 3000);
const RATE = Number(__ENV.RATE || 50);
const DUPLICATE_EVERY = 10;

export const options = {
  scenarios: {
    payments: { executor: 'constant-arrival-rate', rate: RATE, timeUnit: '1s',
                duration: `${PAYMENTS / RATE}s`, preAllocatedVUs: 50, maxVUs: 200 },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
    checks: ['rate==1'],
  },
  summaryTrendStats: ['avg', 'p(50)', 'p(95)', 'p(99)', 'max'],
};

const executionDate = new Date(Date.now() + 7 * 24 * 3600 * 1000).toISOString().slice(0, 10);
const body = JSON.stringify({
  sourceAccount: '02-0500-0123456-00',
  destination: { name: 'John Well', accountNumber: '12-3140-0456789-001' },
  amount: { value: '1250.00', currency: 'NZD' },
  reference: 'load-test',
  requestedExecutionDate: executionDate,
});

export default function () {
  const n = exec.scenario.iterationInTest;
  if (n >= PAYMENTS) {
    return; // k6 can start one extra iteration at the end of the window
  }
  const request = ['POST', `${BASE_URL}/payments`, body,
    { headers: { 'Content-Type': 'application/json', 'Idempotency-Key': uuidv4() } }];

  if (n % DUPLICATE_EVERY !== 0) {
    check(http.request(...request), { 'new payment is 201': (r) => r.status === 201 });
    return;
  }
  // The same payment twice at once: one creates it (201), the other gets it back (200).
  const [a, b] = http.batch([request, request]);
  check(null, {
    'duplicate pair: one 201 and one 200': () => [a.status, b.status].sort().join() === '200,201',
    'duplicate pair: same payment': () => a.json('id') === b.json('id'),
  });
}

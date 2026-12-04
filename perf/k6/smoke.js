// k6 smoke test: login + transfer happy path under light load, with pass/fail thresholds.
// Run:  k6 run perf/k6/smoke.js          (BASE_URL defaults to http://localhost:8080)
//  or:  docker run --rm -i --network host grafana/k6 run - < perf/k6/smoke.js
import http from 'k6/http';
import { check, group, sleep } from 'k6';
import { Rate, Trend } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const PASSWORD = 'Smoke123!';

const transferDuration = new Trend('transfer_duration', true);
const businessErrors = new Rate('business_errors');

export const options = {
  scenarios: {
    smoke: { executor: 'constant-vus', vus: 5, duration: '30s' },
  },
  // WHY thresholds: a smoke test is a gate, not a report. k6 exits non-zero (and CI goes red) if any is breached.
  thresholds: {
    http_req_failed: ['rate<0.01'],                       // < 1% transport/5xx/4xx failures
    'http_req_duration{endpoint:login}': ['p(95)<800'],   // BCrypt makes login deliberately slow-ish
    'http_req_duration{endpoint:transfer}': ['p(95)<500'],
    transfer_duration: ['p(99)<1000'],
    business_errors: ['rate==0'],
    checks: ['rate>0.99'],
  },
};

const json = { 'Content-Type': 'application/json' };

// setup() runs once: register one fresh customer per VU so VUs don't fight over the daily limit.
export function setup() {
  const users = [];
  const stamp = Date.now();
  for (let i = 0; i < 5; i++) {
    const email = `k6.${stamp}.${i}@example.com`;
    const res = http.post(`${BASE_URL}/api/auth/register`, JSON.stringify({
      firstName: 'Load', lastName: `Tester${i}`, email, password: PASSWORD,
    }), { headers: json, tags: { endpoint: 'register' } });
    check(res, { 'registered (201)': (r) => r.status === 201 });
    // New customers start at $0.00 - fund chequing so transfers aren't rejected for insufficient funds.
    const login = http.post(`${BASE_URL}/api/auth/login`, JSON.stringify({ email, password: PASSWORD }),
      { headers: json, tags: { endpoint: 'setup-login' } });
    const token = login.json('token');
    const auth = { ...json, Authorization: `Bearer ${token}` };
    const chequing = http.get(`${BASE_URL}/api/accounts`, { headers: auth }).json().find((a) => a.type === 'CHEQUING');
    const dep = http.post(`${BASE_URL}/api/transactions/deposit`,
      JSON.stringify({ accountId: chequing.id, amount: '1000.00', description: 'k6 funding' }),
      { headers: { ...auth, 'Idempotency-Key': `fund-${stamp}-${i}` }, tags: { endpoint: 'deposit' } });
    check(dep, { 'funded (201)': (r) => r.status === 201 });
    users.push(email);
  }
  return { users };
}

export default function (data) {
  const email = data.users[(__VU - 1) % data.users.length];
  let token;

  group('login', () => {
    const res = http.post(`${BASE_URL}/api/auth/login`, JSON.stringify({ email, password: PASSWORD }),
      { headers: json, tags: { endpoint: 'login' } });
    const ok = check(res, {
      'login 200': (r) => r.status === 200,
      'login returns token': (r) => !!r.json('token'),
    });
    businessErrors.add(!ok);
    token = ok ? res.json('token') : null;
  });
  if (!token) return;

  const auth = { ...json, Authorization: `Bearer ${token}` };

  group('transfer', () => {
    const accounts = http.get(`${BASE_URL}/api/accounts`, { headers: auth, tags: { endpoint: 'accounts' } }).json();
    const chequing = accounts.find((a) => a.type === 'CHEQUING');
    const savings = accounts.find((a) => a.type === 'SAVINGS');

    const res = http.post(`${BASE_URL}/api/transactions/transfer`, JSON.stringify({
      fromAccountId: chequing.id, toAccountId: savings.id, amount: '1.00', description: 'k6 smoke',
    }), {
      headers: { ...auth, 'Idempotency-Key': `${__VU}-${__ITER}-${Date.now()}` },
      tags: { endpoint: 'transfer' },
    });
    transferDuration.add(res.timings.duration);
    const ok = check(res, {
      'transfer 201': (r) => r.status === 201,
      'transfer completed': (r) => r.json('status') === 'COMPLETED',
    });
    businessErrors.add(!ok);
  });

  sleep(1);
}

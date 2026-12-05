/*

    Kiểm thử Yêu cầu phi chức năng (Non-Functional Requirements — NFR)
      - Đo độ trễ API (API Latency Benchmark)
      - Kiểm thử chống Brute-force
      - Kiểm thử bảo mật Rate Limiting (Burst Attack Check)

*/

import { randomUUID } from 'node:crypto';
import { mkdirSync, writeFileSync } from 'node:fs';
import { performance } from 'node:perf_hooks';
import { resolve } from 'node:path';

const API_BASE = 'http://localhost:8080/api/v1';
const ADMIN_USERNAME = process.env.ADMIN_USERNAME || 'quynhan';
const ADMIN_PASSWORD = process.env.ADMIN_PASSWORD || 'Hackingtothegate2000*';
const OUT_FILE = resolve(process.cwd(), 'docs', 'qa', 'nfr-results.json');

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function percentile(sorted, p) {
  if (sorted.length === 0) return 0;
  const idx = Math.min(sorted.length - 1, Math.ceil((p / 100) * sorted.length) - 1);
  return Number(sorted[idx].toFixed(2));
}

function summarize(name, timings, statuses) {
  const sorted = [...timings].sort((a, b) => a - b);
  const sum = sorted.reduce((acc, v) => acc + v, 0);
  const okCount = statuses.filter((s) => s >= 200 && s < 300).length;
  return {
    endpoint: name,
    samples: sorted.length,
    ok: okCount,
    non2xx: sorted.length - okCount,
    minMs: Number((sorted[0] ?? 0).toFixed(2)),
    avgMs: Number((sum / (sorted.length || 1)).toFixed(2)),
    p50Ms: percentile(sorted, 50),
    p95Ms: percentile(sorted, 95),
    maxMs: Number((sorted[sorted.length - 1] ?? 0).toFixed(2)),
  };
}

async function measure(name, count, fn) {
  const timings = [];
  const statuses = [];
  for (let i = 0; i < count; i++) {
    const t0 = performance.now();
    const res = await fn(i);
    const dt = performance.now() - t0;
    timings.push(dt);
    statuses.push(res.status);
  }
  return summarize(name, timings, statuses);
}

async function loginWithWait(identifier, password) {
  for (let i = 0; i < 4; i++) {
    const t0 = performance.now();
    const res = await fetch(`${API_BASE}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ identifier, password }),
    });
    const dt = performance.now() - t0;
    if (res.status === 429) {
      await sleep(62_000);
      continue;
    }
    if (!res.ok) {
      throw new Error(`Login failed: ${res.status} ${await res.text()}`);
    }
    return { tokens: await res.json(), latencyMs: dt, status: res.status };
  }
  throw new Error('Could not login after retries');
}

async function main() {
  mkdirSync(resolve(process.cwd(), 'docs', 'qa'), { recursive: true });

  const adminLogin = await loginWithWait(ADMIN_USERNAME, ADMIN_PASSWORD);
  const adminToken = adminLogin.tokens.accessToken;

  const suf = Date.now().toString(36);
  const insCreds = {
    username: `nfr_ins_${suf}`.slice(0, 28),
    email: `nfr_ins_${suf}@example.com`,
    password: 'QaTest@2026!',
    displayName: 'NFR Instructor',
  };
  const lrnCreds = {
    username: `nfr_lrn_${suf}`.slice(0, 28),
    email: `nfr_lrn_${suf}@example.com`,
    password: 'QaTest@2026!',
    displayName: 'NFR Learner',
  };

  for (const acc of [insCreds, lrnCreds]) {
    const r = await fetch(`${API_BASE}/auth/register`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(acc),
    });
    if (!r.ok) throw new Error(`Register failed: ${r.status}`);
  }

  const insLogin = await loginWithWait(insCreds.username, insCreds.password);
  const lrnLogin = await loginWithWait(lrnCreds.username, lrnCreds.password);
  const insToken = insLogin.tokens.accessToken;
  const lrnToken = lrnLogin.tokens.accessToken;

  const extraLogin = await loginWithWait(lrnCreds.username, lrnCreds.password);
  const loginResult = summarize(
    'POST /api/v1/auth/login (BCrypt + JWT)',
    [adminLogin.latencyMs, insLogin.latencyMs, lrnLogin.latencyMs, extraLogin.latencyMs],
    [200, 200, 200, 200],
  );

  const admAuth = { Authorization: `Bearer ${adminToken}`, 'Content-Type': 'application/json' };
  const insAuth = { Authorization: `Bearer ${insToken}`, 'Content-Type': 'application/json' };
  const lrnAuth = { Authorization: `Bearer ${lrnToken}`, 'Content-Type': 'application/json' };

  // Create & publish a PRACTICE assessment to benchmark assessment + offline sync APIs
  const dummyCourseId = randomUUID();
  const asmRes = await fetch(`${API_BASE}/courses/${dummyCourseId}/assessments`, {
    method: 'POST',
    headers: insAuth,
    body: JSON.stringify({
      lessonId: null,
      title: `NFR Practice ${suf}`,
      description: 'Benchmark quiz',
      mode: 'PRACTICE',
      timeLimitMinutes: 15,
      maxAttempts: null,
    }),
  });
  const asm = await asmRes.json();

  await fetch(`${API_BASE}/assessments/${asm.id}/questions`, {
    method: 'POST',
    headers: insAuth,
    body: JSON.stringify({
      questionOrder: 1,
      questionType: 'MULTIPLE_CHOICE',
      content: '1 + 1 = ?',
      optionsJson: '["1","2","3"]',
      correctAnswer: '2',
      explanation: 'Arithmetic',
      points: 10,
    }),
  });
  await fetch(`${API_BASE}/assessments/${asm.id}/publish`, {
    method: 'POST',
    headers: insAuth,
  });

  const results = [loginResult];

  results.push(
    await measure('GET /api/v1/auth/me', 30, () =>
      fetch(`${API_BASE}/auth/me`, { headers: lrnAuth }),
    ),
  );

  results.push(
    await measure('GET /api/v1/me/preferences', 30, () =>
      fetch(`${API_BASE}/me/preferences`, { headers: lrnAuth }),
    ),
  );

  results.push(
    await measure('PUT /api/v1/me/preferences', 20, () =>
      fetch(`${API_BASE}/me/preferences`, {
        method: 'PUT',
        headers: lrnAuth,
        body: JSON.stringify({ fontScale: 150, theme: 'DARK', highContrast: true }),
      }),
    ),
  );

  results.push(
    await measure('GET /api/v1/categories', 20, () =>
      fetch(`${API_BASE}/categories`, { headers: lrnAuth }),
    ),
  );

  results.push(
    await measure('GET /api/v1/admin/dashboard', 20, () =>
      fetch(`${API_BASE}/admin/dashboard`, { headers: admAuth }),
    ),
  );

  results.push(
    await measure('GET /api/v1/admin/users?q=quynhan&status=ACTIVE', 20, () =>
      fetch(`${API_BASE}/admin/users?q=quynhan&status=ACTIVE`, { headers: admAuth }),
    ),
  );

  results.push(
    await measure('GET /api/v1/offline/practice-packages/{id}', 20, () =>
      fetch(`${API_BASE}/offline/practice-packages/${asm.id}`, { headers: lrnAuth }),
    ),
  );

  results.push(
    await measure('POST /api/v1/offline/sync (practice attempt)', 15, () =>
      fetch(`${API_BASE}/offline/sync`, {
        method: 'POST',
        headers: lrnAuth,
        body: JSON.stringify({
          items: [
            {
              assessmentId: asm.id,
              score: 10,
              startedAt: new Date(Date.now() - 30_000).toISOString(),
              completedAt: new Date().toISOString(),
            },
          ],
        }),
      }),
    ),
  );

  results.push(
    await measure('GET /api/v1/courses (known bug: sub_title mismatch)', 5, () =>
      fetch(`${API_BASE}/courses`, { headers: lrnAuth }),
    ),
  );

  // Security check: trigger RateLimitFilter (burst login > 5 in 1 min)
  const burstStatuses = [];
  for (let i = 0; i < 6; i++) {
    const r = await fetch(`${API_BASE}/auth/login`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ identifier: lrnCreds.username, password: 'WrongPassword1!' }),
    });
    burstStatuses.push(r.status);
  }

  const output = {
    measuredAt: new Date().toISOString(),
    environment: 'localhost Windows + Docker PostgreSQL 17.12 + Spring Boot 4.1.2 (Java 27)',
    latencyBenchmarks: results,
    rateLimitBurstCheck: {
      statuses: burstStatuses,
      triggered429: burstStatuses.includes(429),
    },
  };

  writeFileSync(OUT_FILE, JSON.stringify(output, null, 2), 'utf-8');
  console.log(JSON.stringify(output, null, 2));
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});

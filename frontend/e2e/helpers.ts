import type { APIRequestContext, Page } from '@playwright/test';

export const API_BASE = 'http://localhost:8080/api/v1';


/**
 * Admin credentials come only from the environment; there is deliberately no fallback
 * so that no real password is ever committed. Read lazily (not at import time) so that
 * specs which never log in as admin still run without these variables.
 */
export function getAdminCreds(): { identifier: string; password: string } {
  const identifier = process.env.ADMIN_USERNAME;
  const password = process.env.ADMIN_PASSWORD;
  if (!identifier || !password) {
    throw new Error(
      'Set ADMIN_USERNAME and ADMIN_PASSWORD (a throw-away admin) before running e2e',
    );
  }
  return { identifier, password };
}

export interface TestAccount {
  username: string;
  email: string;
  password: string;
  displayName: string;
  id?: string;
  accessToken?: string;
  refreshToken?: string;
}

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

let cachedAdmin: { accessToken: string; refreshToken: string } | null = null;

export function uniqueAccount(prefix: string): TestAccount {
  const suffix = `${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`;
  return {
    username: `${prefix}_${suffix}`.slice(0, 28),
    email: `${prefix}_${suffix}@example.com`,
    password: 'QaTest@2026!',
    displayName: `QA ${prefix.toUpperCase()}`,
  };
}

export async function loginWithRetry(
  request: APIRequestContext,
  identifier: string,
  password: string,
): Promise<{ accessToken: string; refreshToken: string }> {
  for (let attempt = 0; attempt < 3; attempt++) {
    const res = await request.post(`${API_BASE}/auth/login`, {
      data: { identifier, password },
    });
    if (res.ok()) {
      return (await res.json()) as { accessToken: string; refreshToken: string };
    }
    if (res.status() === 429) {
      await sleep(62_000);
      continue;
    }
    throw new Error(`Login failed (${res.status()}): ${await res.text()}`);
  }
  throw new Error('Login failed after rate-limit retries');
}

export async function registerAndLogin(
  request: APIRequestContext,
  prefix: string,
): Promise<Required<TestAccount>> {
  const acc = uniqueAccount(prefix);
  // Register shares the 5 requests/minute/IP limiter with login, so back off on 429 like loginWithRetry does.
  let reg = await request.post(`${API_BASE}/auth/register`, {
    data: {
      username: acc.username,
      email: acc.email,
      password: acc.password,
      displayName: acc.displayName,
    },
  });
  for (let attempt = 0; attempt < 3 && reg.status() === 429; attempt++) {
    await sleep(62_000);
    reg = await request.post(`${API_BASE}/auth/register`, {
      data: {
        username: acc.username,
        email: acc.email,
        password: acc.password,
        displayName: acc.displayName,
      },
    });
  }
  if (!reg.ok()) {
    throw new Error(`Register failed (${reg.status()}): ${await reg.text()}`);
  }
  const profile = await reg.json();
  const tokens = await loginWithRetry(request, acc.username, acc.password);

  return {
    ...acc,
    id: profile.id,
    accessToken: tokens.accessToken,
    refreshToken: tokens.refreshToken,
  };
}

export async function loginAdmin(request: APIRequestContext) {
  if (cachedAdmin) {
    return cachedAdmin;
  }
  const creds = getAdminCreds();
  cachedAdmin = await loginWithRetry(request, creds.identifier, creds.password);
  return cachedAdmin;
}

export async function loginViaUi(
  page: Page,
  identifier: string,
  password: string,
  expectedUrlPattern: RegExp,
) {
  for (let attempt = 0; attempt < 3; attempt++) {
    // A signed-in visitor opening /auth/login is redirected away (no form to fill), so end any
    // previous session first. sessionStorage is only reachable from a page of the app's origin.
    await page.goto('/');
    await page.evaluate(() => sessionStorage.clear());
    await page.goto(`/auth/login?as=${expectedUrlPattern.source.includes('admin') ? 'admin' : 'learner'}`);
    await page.locator('#identifier').fill(identifier);
    await page.locator('#password').fill(password);

    const [loginResp] = await Promise.all([
      page.waitForResponse((r) => r.url().includes('/api/v1/auth/login')),
      page.getByRole('button', { name: 'Log in' }).click(),
    ]);

    if (loginResp.status() === 429) {
      await sleep(62_000);
      continue;
    }
    if (!loginResp.ok()) {
      throw new Error(`UI login failed (${loginResp.status()}): ${await loginResp.text()}`);
    }
    await page.waitForURL(expectedUrlPattern, { timeout: 10_000 });
    return;
  }
  throw new Error('UI login failed after rate-limit retries');
}

export function authHeaders(token: string) {
  return { Authorization: `Bearer ${token}` };
}

export async function ensurePublicCategory(
  request: APIRequestContext,
  adminToken: string,
): Promise<{ id: string; usedFallback: boolean }> {
  const res = await request.post(`${API_BASE}/categories/add`, {
    headers: authHeaders(adminToken),
    data: {
      title: `QA Category ${Date.now()}`,
      description: 'E2E automated test category',
      status: 'PUBLIC',
    },
  });
  if (res.ok()) {
    const body = await res.json();
    return { id: body.id as string, usedFallback: false };
  }
  // Known backend bug: CategoryEntity.of sets UUID before @GeneratedValue save -> 409 CONCURRENT_UPDATE
  const list = await request.get(`${API_BASE}/categories`, {
    headers: authHeaders(adminToken),
  });
  if (!list.ok()) {
    throw new Error(`Cannot list categories (${list.status()}): ${await list.text()}`);
  }
  const cats = (await list.json()) as Array<{ id: string }>;
  if (cats.length === 0) {
    throw new Error(`POST /categories/add returned ${res.status()} and no seeded category exists`);
  }
  return { id: cats[0].id, usedFallback: true };
}


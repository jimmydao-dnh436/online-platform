import type { APIRequestContext, Page } from '@playwright/test';

export const API_BASE = 'http://localhost:8080/api/v1';


// Tài khoản Admin mặc định (ưu tiên lấy từ biến môi trường nếu có)
export const ADMIN_CREDS = {
  identifier: process.env.ADMIN_USERNAME || 'quynhan',
  password: process.env.ADMIN_PASSWORD || 'Hackingtothegate2000*',
};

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

// Đăng ký tài khoản mới và đăng nhập lấy JWT.
// RateLimitFilter bản mới áp giới hạn 5 req/phút/IP cho cả /auth/register lẫn /auth/login,
// nên cần vòng lặp retry chờ 62s khi gặp HTTP 429 để bộ test chạy xuyên suốt.
export async function registerAndLogin(
  request: APIRequestContext,
  prefix: string,
): Promise<Required<TestAccount>> {
  const acc = uniqueAccount(prefix);
  let profile: { id: string } | null = null;

  for (let attempt = 0; attempt < 3; attempt++) {
    const reg = await request.post(`${API_BASE}/auth/register`, {
      data: {
        username: acc.username,
        email: acc.email,
        password: acc.password,
        displayName: acc.displayName,
      },
    });
    if (reg.ok()) {
      profile = await reg.json();
      break;
    }
    if (reg.status() === 429) {
      await sleep(62_000);
      continue;
    }
    throw new Error(`Register failed (${reg.status()}): ${await reg.text()}`);
  }
  if (!profile) {
    throw new Error('Register failed after rate-limit retries');
  }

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
  cachedAdmin = await loginWithRetry(request, ADMIN_CREDS.identifier, ADMIN_CREDS.password);
  return cachedAdmin;
}

export async function loginViaUi(
  page: Page,
  identifier: string,
  password: string,
  expectedUrlPattern: RegExp,
) {
  for (let attempt = 0; attempt < 3; attempt++) {
    await page.goto('/auth/login');
    await page.locator('#identifier').fill(identifier);
    await page.locator('#password').fill(password);

    const [loginResp] = await Promise.all([
      page.waitForResponse((r) => r.url().includes('/api/v1/auth/login')),
      page.getByRole('button', { name: 'Log In' }).click(),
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
  // Fallback: nếu POST /categories/add không thành công thì lấy danh mục PUBLIC có sẵn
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


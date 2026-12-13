// Minimal REST client for the seed script: Problem Details errors, 429 retry and a client-side
// throttle for the rate-limited auth endpoints. Uses only the built-in fetch (Node >= 22).

const WINDOW_MS = 60_000;
// The backend allows 5 attempts per minute per client IP and per path. Staying at 4 leaves headroom for
// other clients on the same machine (browser, e2e) and for clock skew between this script and the server.
const AUTH_BUDGET = 4;
const RETRY_WAIT_MS = 62_000;
const MAX_RETRIES = 3;
const REQUEST_TIMEOUT_MS = 20_000;
// Buckets are per path on the server, so login and register are throttled separately here too.
const THROTTLED_PATHS = new Set(['/auth/login', '/auth/register']);

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/** Error carrying the HTTP status and the machine-readable `code` of the Problem Details body. */
export class ApiError extends Error {
  constructor(method, path, status, code, detail) {
    // Only route, status and code are reported: bodies may echo user input and never contain secrets here.
    super(`${method} ${path} -> ${status} ${code ?? ''} ${detail ?? ''}`.trim());
    this.status = status;
    this.code = code;
  }
}

export function createClient({ baseUrl, log = console.log }) {
  const authCalls = new Map(); // path -> timestamps of calls inside the current window

  async function throttle(path) {
    if (!THROTTLED_PATHS.has(path)) return;
    const now = Date.now();
    const calls = (authCalls.get(path) ?? []).filter((t) => now - t < WINDOW_MS);
    if (calls.length >= AUTH_BUDGET) {
      const waitMs = calls[0] + WINDOW_MS - now + 1_000;
      log(`  [rate limit] ${path}: ${calls.length} calls in the last minute, waiting ${Math.ceil(waitMs / 1000)}s`);
      await sleep(waitMs);
    }
    // Recompute after the wait so expired entries do not count against the next window.
    const after = Date.now();
    const fresh = (authCalls.get(path) ?? []).filter((t) => after - t < WINDOW_MS);
    fresh.push(after);
    authCalls.set(path, fresh);
  }

  /** One HTTP exchange without auth handling; returns { status, data }. Retries 429 up to MAX_RETRIES. */
  async function send(method, path, { body, token } = {}) {
    for (let attempt = 0; ; attempt++) {
      await throttle(path);
      let res;
      try {
        res = await fetch(baseUrl + path, {
          method,
          headers: {
            Accept: 'application/json',
            ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
            ...(token ? { Authorization: `Bearer ${token}` } : {}),
          },
          body: body === undefined ? undefined : JSON.stringify(body),
          signal: AbortSignal.timeout(REQUEST_TIMEOUT_MS),
        });
      } catch (err) {
        throw new Error(`${method} ${path} -> no response (${err.cause?.code ?? err.name}); is the backend up?`);
      }
      const text = await res.text();
      let data = null;
      try {
        data = text ? JSON.parse(text) : null;
      } catch {
        data = null; // Non-JSON body (e.g. a proxy error page): the status alone is enough to report.
      }
      if (res.status === 429 && attempt < MAX_RETRIES) {
        log(`  [rate limit] ${method} ${path} got 429, waiting ${RETRY_WAIT_MS / 1000}s (retry ${attempt + 1}/${MAX_RETRIES})`);
        authCalls.delete(path); // The server's window restarts after the wait, so our own count is stale.
        await sleep(RETRY_WAIT_MS);
        continue;
      }
      return { status: res.status, data };
    }
  }

  function fail(method, path, { status, data }) {
    return new ApiError(method, path, status, data?.code, data?.detail ?? data?.title);
  }

  /** Public (no token) request; throws ApiError unless the status is 2xx or listed in `allow`. */
  async function publicCall(method, path, body, allow = []) {
    const out = await send(method, path, { body });
    if (out.status >= 200 && out.status < 300) return out;
    if (allow.includes(out.status)) return out;
    throw fail(method, path, out);
  }

  /** A signed-in actor. Tokens stay in memory only; they are never logged or written to disk. */
  function newSession(username, password) {
    return { username, password, access: null, refresh: null, expiresAt: 0 };
  }

  function store(session, tokens) {
    session.access = tokens.accessToken;
    session.refresh = tokens.refreshToken;
    session.expiresAt = Date.now() + (tokens.expiresIn ?? 300) * 1000;
  }

  async function login(session) {
    const out = await send('POST', '/auth/login', { body: { identifier: session.username, password: session.password } });
    if (out.status !== 200) throw fail('POST', '/auth/login', out);
    store(session, out.data);
  }

  async function refresh(session) {
    // Refresh is not rate limited, so prefer it over a second login. A failed refresh falls back to login.
    const out = session.refresh ? await send('POST', '/auth/refresh', { body: { refreshToken: session.refresh } }) : null;
    if (out?.status === 200) store(session, out.data);
    else await login(session);
  }

  /** Authenticated request. Renews the token shortly before expiry and once more after a 401. */
  async function call(session, method, path, body, allow = []) {
    if (!session.access) await login(session);
    else if (Date.now() > session.expiresAt - 30_000) await refresh(session);
    let out = await send(method, path, { body, token: session.access });
    if (out.status === 401) {
      await refresh(session);
      out = await send(method, path, { body, token: session.access });
    }
    if (out.status >= 200 && out.status < 300) return out;
    if (allow.includes(out.status)) return out;
    throw fail(method, path, out);
  }

  return { publicCall, call, newSession, login };
}

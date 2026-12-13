import {
  clearTokens,
  getAccessToken,
  hasStoredSession,
  refreshToken,
} from "./authService";
import { API_BASE_URL } from "./config";
import { ApiError, networkError, readApiError } from "./errors";
import { emitSessionExpired, type SessionEndReason } from "./session";

// Re-exported so feature code has one import path for everything API related.
export { ApiError, errorMessage, isCode } from "./errors";

/**
 * RequestInit plus `json`: pass any serialisable value and it is stringified with the
 * `Content-Type: application/json` header. A plain string `body` is also sent as JSON unless the
 * caller sets its own Content-Type (FormData and Blob bodies are left untouched).
 */
export interface ApiRequestInit extends Omit<RequestInit, "body"> {
  body?: BodyInit | null;
  json?: unknown;
}

// Single-flight refresh: when several requests hit 401 together, only one refresh call is made and
// all of them wait on the same promise (like sync.Once / singleflight in Go).
let refreshPromise: Promise<void> | null = null;

const getNewAccessToken = (): Promise<void> => {
  if (!refreshPromise) {
    refreshPromise = refreshToken()
      .then(() => {})
      .finally(() => {
        refreshPromise = null;
      });
  }
  return refreshPromise;
};

// An aborted request (component unmounted) is a cancellation, not a network failure.
const isAbort = (error: unknown): boolean =>
  error instanceof DOMException && error.name === "AbortError";

const sendRequest = async (
  endpoint: string,
  init: ApiRequestInit,
  accessToken: string | null,
): Promise<Response> => {
  const { json, body, ...rest } = init;
  const headers = new Headers(rest.headers);

  if (accessToken) {
    headers.set("Authorization", `Bearer ${accessToken}`);
  }

  let payload = body;
  if (json !== undefined) {
    payload = JSON.stringify(json);
  }
  if (typeof payload === "string" && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }

  try {
    return await fetch(`${API_BASE_URL}${endpoint}`, {
      ...rest,
      headers,
      body: payload,
    });
  } catch (error) {
    if (isAbort(error)) {
      throw error;
    }
    throw networkError();
  }
};

// The refresh was refused by the server (4xx other than 429), so the session cannot continue.
// Network errors and 5xx are transient and must not log the user out.
const isDefinitiveRefusal = (error: unknown): boolean =>
  error instanceof ApiError &&
  error.status >= 400 &&
  error.status < 500 &&
  error.status !== 429;

// A locked account shows up either on the original 401 (AccountStateFilter) or on the refresh
// answer (403 ACCOUNT_LOCKED); everything else is an ordinary expiry or revocation.
const endReason = (...errors: unknown[]): SessionEndReason =>
  errors.some((error) => error instanceof ApiError && error.code === "ACCOUNT_LOCKED")
    ? "locked"
    : "expired";

const endSession = (reason: SessionEndReason) => {
  clearTokens();
  emitSessionExpired(reason);
};

/**
 * Low-level request that returns the raw Response. On 401 it refreshes the token once and retries
 * once. 403 and 429 are returned as-is (they are not authentication problems). Throws ApiError only
 * for transport failures (status 0, code NETWORK_ERROR) or a refresh that was refused.
 */
export const apiFetch = async (
  endpoint: string,
  init: ApiRequestInit = {},
): Promise<Response> => {
  const sentToken = getAccessToken();
  const response = await sendRequest(endpoint, init, sentToken);

  // A guest has nothing to refresh, so a 401 is just the answer.
  if (response.status !== 401 || !hasStoredSession()) {
    return response;
  }

  // Keep the code of the first 401 (e.g. ACCOUNT_LOCKED / TOKEN_REVOKED) to word the final message.
  const firstError = await readApiError(response.clone());

  // PUT /auth/me/password answers a wrong current password with 401 INVALID_CREDENTIALS. That is a
  // validation result, not an expired token: refreshing and retrying would repeat it and then log
  // the user out for a typo.
  if (firstError.code === "INVALID_CREDENTIALS") {
    return response;
  }

  try {
    // If another request already rotated the token while this one was in flight, retry directly.
    if (getAccessToken() === sentToken) {
      await getNewAccessToken();
    }
  } catch (error) {
    if (isDefinitiveRefusal(error)) {
      endSession(endReason(firstError, error));
    }
    throw error;
  }

  const retried = await sendRequest(endpoint, init, getAccessToken());

  // A freshly issued token was still refused: the account or token state is not recoverable here.
  if (retried.status === 401) {
    endSession(endReason(firstError, await readApiError(retried.clone())));
  }
  return retried;
};

/**
 * Calls the API and returns the parsed JSON body, or throws ApiError for any non-2xx answer.
 * 204/205 and empty bodies resolve to undefined (use `apiJson<void>`).
 */
export const apiJson = async <T>(
  endpoint: string,
  init: ApiRequestInit = {},
): Promise<T> => {
  const response = await apiFetch(endpoint, init);

  if (!response.ok) {
    throw await readApiError(response);
  }

  if (response.status === 204 || response.status === 205) {
    return undefined as T;
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }

  try {
    return JSON.parse(text) as T;
  } catch {
    throw new ApiError({
      status: response.status,
      code: "INVALID_RESPONSE",
      detail: "The server sent a response that could not be read.",
    });
  }
};

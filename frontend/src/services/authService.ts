import { API_BASE_URL } from "./config";
import { ApiError, networkError, readApiError } from "./errors";

const AUTH_URL = `${API_BASE_URL}/auth`;

const ACCESS_TOKEN_KEY = "accessToken";
const REFRESH_TOKEN_KEY = "refreshToken";
const PROFILE_KEY = "offlineProfile";

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
}

// Body of GET /auth/me. The platform role is a single value (USER or ADMIN); instructor and
// learner abilities are per-course and come from course endpoints, not from this profile.
export type PlatformRole = "USER" | "ADMIN";

export interface ProfileResponse {
  id: string;
  username: string;
  email: string;
  displayName: string;
  platformRole: PlatformRole;
  status: "ACTIVE" | "LOCKED";
  createdAt: string;
}

export interface RegisterRequest {
  username: string;
  email: string;
  password: string;
  displayName: string;
}

export const getAccessToken = (): string | null =>
  sessionStorage.getItem(ACCESS_TOKEN_KEY);

export const hasStoredSession = (): boolean =>
  getAccessToken() !== null || sessionStorage.getItem(REFRESH_TOKEN_KEY) !== null;

export const clearTokens = () => {
  sessionStorage.removeItem(ACCESS_TOKEN_KEY);
  sessionStorage.removeItem(REFRESH_TOKEN_KEY);
  sessionStorage.removeItem(PROFILE_KEY);
  for (const key of Object.keys(sessionStorage)) if (key.startsWith("assessment-draft:")) sessionStorage.removeItem(key);
};

export const cacheProfile = (profile: ProfileResponse) => sessionStorage.setItem(PROFILE_KEY, JSON.stringify(profile));
export const offlineProfile = (): ProfileResponse | null => {
  try { return JSON.parse(sessionStorage.getItem(PROFILE_KEY) ?? "null") as ProfileResponse | null; }
  catch { return null; }
};

const storeTokens = (tokens: AuthResponse) => {
  sessionStorage.setItem(ACCESS_TOKEN_KEY, tokens.accessToken);
  sessionStorage.setItem(REFRESH_TOKEN_KEY, tokens.refreshToken);
};

// Unauthenticated JSON POST used by login/register/refresh/logout. These calls must not go through
// apiFetch: a 401 here means "wrong credentials" or "refresh rejected", not "refresh and retry".
const postJson = async (path: string, body: unknown): Promise<Response> => {
  try {
    return await fetch(`${AUTH_URL}${path}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body),
    });
  } catch {
    throw networkError();
  }
};

export const login = async (
  identifier: string,
  password: string,
): Promise<AuthResponse> => {
  const response = await postJson("/login", { identifier, password });

  if (!response.ok) {
    throw await readApiError(response);
  }

  const data = (await response.json()) as AuthResponse;
  storeTokens(data);
  return data;
};

/** Creates an account. The backend returns no tokens; the caller sends the user to log in. */
export const register = async (request: RegisterRequest): Promise<void> => {
  const response = await postJson("/register", request);

  if (!response.ok) {
    throw await readApiError(response);
  }
};

// Statuses that mean the refresh token itself was refused (as opposed to a transient failure).
const REFRESH_REJECTED = new Set([400, 401, 403]);

/**
 * Swaps the refresh token for a new pair. Tokens are cleared ONLY when the server rejects the
 * refresh token; a network error or 5xx keeps them so a flaky connection does not log the user out.
 */
export const refreshToken = async (): Promise<AuthResponse> => {
  const currentRefreshToken = sessionStorage.getItem(REFRESH_TOKEN_KEY);

  if (!currentRefreshToken) {
    throw new ApiError({
      status: 401,
      code: "NO_REFRESH_TOKEN",
      detail: "No refresh token available.",
    });
  }

  const response = await postJson("/refresh", {
    refreshToken: currentRefreshToken,
  });

  if (!response.ok) {
    if (REFRESH_REJECTED.has(response.status)) {
      clearTokens();
    }
    throw await readApiError(response);
  }

  const data = (await response.json()) as AuthResponse;
  storeTokens(data);
  return data;
};

/** Best-effort server-side logout; local tokens are always removed, even when the call fails. */
export const logout = async (): Promise<void> => {
  const currentRefreshToken = sessionStorage.getItem(REFRESH_TOKEN_KEY);

  try {
    if (currentRefreshToken) {
      await postJson("/logout", { refreshToken: currentRefreshToken });
    }
  } catch {
    // Ignored on purpose: the user wants out regardless of the network state.
  } finally {
    clearTokens();
  }
};

/**
 * Asks the backend to e-mail reset instructions. The backend answers 202 whether or not the address
 * belongs to an account (so accounts cannot be probed); callers must show a neutral message either way.
 */
export const forgotPassword = async (email: string): Promise<void> => {
  const response = await postJson("/forgot-password", { email });

  if (!response.ok) {
    throw await readApiError(response);
  }
};

/** Sets a new password with the token from the reset e-mail (204). Fails with INVALID_RESET_TOKEN. */
export const resetPassword = async (
  resetToken: string,
  newPassword: string,
): Promise<void> => {
  const response = await postJson("/reset-password", { resetToken, newPassword });

  if (!response.ok) {
    throw await readApiError(response);
  }
};

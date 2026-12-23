import { COMMUNITY_DRAFT_PREFIX } from "../hooks/useDraft";
import { API_BASE_URL } from "./config";
import { ApiError, networkError, readApiError } from "./errors";

const AUTH_URL = `${API_BASE_URL}/auth`;

const ACCESS_TOKEN_KEY = "accessToken";
const REFRESH_TOKEN_KEY = "refreshToken";
const PROFILE_KEY = "offlineProfile";
const LOGOUT_WAIT_MS = 3000;
// localStorage: survives closing the app, so content downloaded on this device stays readable offline.
const DEVICE_PROFILE_KEY = "deviceProfile";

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

// Assessment drafts are deliberately NOT removed here: an expired session must not lose answers.
export const clearTokens = () => {
  sessionStorage.removeItem(ACCESS_TOKEN_KEY);
  sessionStorage.removeItem(REFRESH_TOKEN_KEY);
  sessionStorage.removeItem(PROFILE_KEY);
};

/** Removes unsent assessment answers and discussion or announcement text kept in this tab. Only an explicit logout calls this. */
export const clearAssessmentDrafts = () => {
  for (const key of Object.keys(sessionStorage)) {
    if (key.startsWith("assessment-draft:") || key.startsWith(COMMUNITY_DRAFT_PREFIX)) sessionStorage.removeItem(key);
  }
};

/** Keeps the profile for this tab, plus a minimal identity (no token, e-mail or role) for the device. */
export const cacheProfile = (profile: ProfileResponse) => {
  sessionStorage.setItem(PROFILE_KEY, JSON.stringify(profile));
  const { id, username, displayName } = profile;
  localStorage.setItem(DEVICE_PROFILE_KEY, JSON.stringify({ id, username, displayName }));
};

const readProfile = (storage: Storage, key: string): ProfileResponse | null => {
  try { return JSON.parse(storage.getItem(key) ?? "null") as ProfileResponse | null; }
  catch { return null; }
};

/** Profile of the session held by this tab. */
export const offlineProfile = (): ProfileResponse | null => readProfile(sessionStorage, PROFILE_KEY);

/**
 * Who was last signed in on this device, for offline use after the app was closed. The role is
 * always USER: nothing stored on the device may open administrator screens.
 */
export const deviceProfile = (): ProfileResponse | null => {
  const saved = readProfile(localStorage, DEVICE_PROFILE_KEY);
  return saved?.id
    ? { id: saved.id, username: saved.username, displayName: saved.displayName, email: "", platformRole: "USER", status: "ACTIVE", createdAt: "" }
    : null;
};

/** Forgets the device identity, but only if it still belongs to `userId` (another tab may have changed it). */
export const forgetDeviceProfile = (userId: string | undefined) => {
  if (userId && deviceProfile()?.id === userId) localStorage.removeItem(DEVICE_PROFILE_KEY);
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
  // A logout may have ended the session while this request was in flight; do not bring it back.
  if (sessionStorage.getItem(REFRESH_TOKEN_KEY) === currentRefreshToken) storeTokens(data);
  return data;
};

/** Best-effort server-side logout; local tokens are always removed, even when the call fails. */
export const logout = async (): Promise<void> => {
  const currentRefreshToken = sessionStorage.getItem(REFRESH_TOKEN_KEY);

  // Forget the session first, so a slow or hanging server cannot leave this tab signed in.
  clearTokens();
  if (!currentRefreshToken) return;

  // Bounded wait; a failure is ignored on purpose, the user wants out regardless of the network state.
  await Promise.race([
    postJson("/logout", { refreshToken: currentRefreshToken }).catch(() => undefined),
    new Promise((resolve) => setTimeout(resolve, LOGOUT_WAIT_MS)),
  ]);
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

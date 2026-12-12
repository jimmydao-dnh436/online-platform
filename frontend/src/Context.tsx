import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type ReactNode,
} from "react";

import { AuthContext, type AuthContextType } from "./authContext";
import {
  login as loginRequest,
  logout as logoutRequest,
  clearTokens,
  cacheProfile,
  hasStoredSession,
  offlineProfile,
  type ProfileResponse,
} from "./services/authService";
import { apiJson } from "./services/api";
import { ApiError } from "./services/errors";
import { onSessionExpired, type SessionEndReason } from "./services/session";
import { clearOfflineAccount, syncOffline, syncPractice } from "./services/offlineLearning";

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const [user, setUser] = useState<ProfileResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  // Why the last session ended; null for a guest who never had one or after it was shown/dismissed.
  const [sessionEnd, setSessionEnd] = useState<SessionEndReason | null>(null);

  // While the stored session is restored, a failed refresh just means "stale token": the visitor
  // stays a guest and is not pushed to the login page. Only an expiry during use is announced.
  const restoring = useRef(true);

  useEffect(() => {
    let cancelled = false;

    const restoreSession = async () => {
      if (!hasStoredSession()) {
        restoring.current = false;
        setIsLoading(false);
        return;
      }

      try {
        const profile = await apiJson<ProfileResponse>("/auth/me");
        cacheProfile(profile);
        if (!cancelled) setUser(profile);
      } catch (error) {
        // Keep the tokens on transient failures (offline, 5xx) so a reload can recover; drop them
        // when the server refused them.
        const transient =
          error instanceof ApiError && (error.status === 0 || error.status >= 500);
        if (!transient) clearTokens();
        if (!cancelled) setUser(transient && !navigator.onLine ? offlineProfile() : null);
      } finally {
        restoring.current = false;
        if (!cancelled) setIsLoading(false);
      }
    };

    void restoreSession();

    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    if (!user) return;
    const sync = () => { if (navigator.onLine) { void syncOffline(user.id); void syncPractice(user.id); } };
    window.addEventListener("online", sync);
    sync();
    return () => window.removeEventListener("online", sync);
  }, [user]);

  // The API layer announces a refused refresh; reset the user so no screen keeps showing
  // "logged in". No navigation happens here: RequireAuth sends the visitor to the login page only
  // when they are on a protected route, and hands it the reason below.
  useEffect(
    () =>
      onSessionExpired((reason) => {
        setUser(null);
        if (!restoring.current) setSessionEnd(reason);
      }),
    [],
  );

  const clearSessionEnd = useCallback(() => setSessionEnd(null), []);

  const login = useCallback(async (identifier: string, password: string) => {
    try {
      await loginRequest(identifier, password);
      const profile = await apiJson<ProfileResponse>("/auth/me");
      cacheProfile(profile);
      setUser(profile);
      setSessionEnd(null);
      return profile;
    } catch (error) {
      clearTokens();
      setUser(null);
      throw error;
    }
  }, []);

  const terminateSession = useCallback(async (reason: SessionEndReason) => {
    try {
      // Best effort: the server may already have revoked the refresh token; logoutRequest never throws
      // and always clears the local tokens.
      await logoutRequest();
    } finally {
      setUser(null);
      setSessionEnd(reason);
    }
  }, []);

  const logout = useCallback(async () => {
    try {
      await logoutRequest();
    } finally {
      if (user) await clearOfflineAccount(user.id).catch(() => undefined);
      setUser(null);
      setSessionEnd(null);
    }
  }, [user]);

  const value = useMemo<AuthContextType>(
    () => ({
      user,
      isAuthenticated: user !== null,
      isAdmin: user?.platformRole === "ADMIN",
      isLoading,
      sessionEnd,
      clearSessionEnd,
      terminateSession,
      login,
      logout,
    }),
    [user, isLoading, sessionEnd, clearSessionEnd, terminateSession, login, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};

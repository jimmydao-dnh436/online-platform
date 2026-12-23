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
  clearAssessmentDrafts,
  cacheProfile,
  deviceProfile,
  forgetDeviceProfile,
  hasStoredSession,
  offlineProfile,
  type ProfileResponse,
} from "./services/authService";
import { apiJson } from "./services/api";
import { ApiError } from "./services/errors";
import { onSessionExpired, type SessionEndReason } from "./services/session";
import { clearOfflineAccount, countUnsynced, settleSaves, syncOffline, syncPractice } from "./services/offlineLearning";
import AccountNotices from "./components/AccountNotices";
import ConfirmDialog from "./components/ui/ConfirmDialog";

export const AuthProvider = ({ children }: { children: ReactNode }) => {
  const [user, setUser] = useState<ProfileResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  // Why the last session ended; null for a guest who never had one or after it was shown/dismissed.
  const [sessionEnd, setSessionEnd] = useState<SessionEndReason | null>(null);

  // While the stored session is restored, a failed refresh just means "stale token": the visitor
  // stays a guest and is not pushed to the login page. Only an expiry during use is announced.
  const restoring = useRef(true);
  // True when the app was reopened offline: the user is known from this device, with no token.
  const [offlineRestored, setOfflineRestored] = useState(false);
  const isOfflineSession = offlineRestored && user !== null;
  // Account of this tab's session, still known after the tokens (and tab profile) are cleared.
  const sessionUserId = useRef<string | undefined>(undefined);
  // Logout waiting for the user to accept that unsynced work will be deleted.
  const [discard, setDiscard] = useState<{ count: number; answer: (accepted: boolean) => void } | null>(null);
  const loggingOut = useRef(false);

  useEffect(() => {
    let cancelled = false;

    const restoreSession = async () => {
      if (!hasStoredSession()) {
        // Online without tokens means guest; offline, this device still knows who downloaded the content.
        const saved = navigator.onLine ? null : deviceProfile();
        if (saved) {
          setUser(saved);
          setOfflineRestored(true);
        }
        restoring.current = false;
        setIsLoading(false);
        return;
      }

      sessionUserId.current = offlineProfile()?.id;
      try {
        const profile = await apiJson<ProfileResponse>("/auth/me");
        cacheProfile(profile);
        sessionUserId.current = profile.id;
        if (!cancelled) setUser(profile);
      } catch (error) {
        // Keep the tokens on transient failures (offline, 5xx) so a reload can recover; drop them
        // when the server refused them.
        const transient =
          error instanceof ApiError && (error.status === 0 || error.status >= 500);
        if (!transient) clearTokens();
        if (error instanceof ApiError && (error.status === 401 || error.status === 403)) {
          forgetDeviceProfile(sessionUserId.current);
        }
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
        // The server refused this account, so it is not restored offline. Downloaded data and unsynced
        // work stay (keyed by account) until it logs in again.
        forgetDeviceProfile(sessionUserId.current);
        setUser(null);
        if (!restoring.current) setSessionEnd(reason);
      }),
    [],
  );

  const clearSessionEnd = useCallback(() => setSessionEnd(null), []);

  const login = useCallback(async (identifier: string, password: string, options?: { adminOnly?: boolean }) => {
    try {
      await loginRequest(identifier, password);
      const profile = await apiJson<ProfileResponse>("/auth/me");
      if (options?.adminOnly && profile.platformRole !== "ADMIN") {
        await logoutRequest();
        throw new ApiError({ status: 403, code: "NOT_ADMIN_ACCOUNT", detail: "This account is not an administrator." });
      }
      cacheProfile(profile);
      sessionUserId.current = profile.id;
      setUser(profile);
      setOfflineRestored(false);
      setSessionEnd(null);
      return profile;
    } catch (error) {
      clearTokens();
      // A network failure or a refused administrator sign-in says nothing about who is using the device; keep
      // an offline session.
      if (!(error instanceof ApiError && (error.status === 0 || error.code === "NOT_ADMIN_ACCOUNT"))) setUser(null);
      throw error;
    }
  }, []);

  const terminateSession = useCallback(async (reason: SessionEndReason) => {
    try {
      // Best effort: the server may already have revoked the refresh token; logoutRequest never throws
      // and always clears the local tokens.
      await logoutRequest();
    } finally {
      forgetDeviceProfile(sessionUserId.current);
      setUser(null);
      setSessionEnd(reason);
    }
  }, []);

  // Explicit logout removes this account's data from the device, so queued work is sent first and
  // the user must accept the loss of whatever could not be sent.
  const logout = useCallback(async (beforeSignOut?: () => void) => {
    if (loggingOut.current) return;
    loggingOut.current = true;
    try {
      if (user) {
        // A save still on its way may land in the queue: count only after it has finished.
        await settleSaves();
        if (navigator.onLine) {
          await syncOffline(user.id).catch(() => undefined);
          await syncPractice(user.id).catch(() => undefined);
        }
        // If the device database cannot be read, nothing could have been queued in it.
        const count = await countUnsynced(user.id).catch(() => 0);
        if (count > 0) {
          const accepted = await new Promise<boolean>((resolve) => setDiscard({ count, answer: resolve }));
          setDiscard(null);
          if (!accepted) return;
        }
      }
      beforeSignOut?.();
      try {
        await logoutRequest();
      } finally {
        clearAssessmentDrafts();
        if (user) {
          forgetDeviceProfile(user.id);
          await clearOfflineAccount(user.id).catch(() => undefined);
        }
        setUser(null);
        setSessionEnd(null);
      }
    } finally {
      loggingOut.current = false;
    }
  }, [user]);

  const value = useMemo<AuthContextType>(
    () => ({
      user,
      isAuthenticated: user !== null,
      isOfflineSession,
      isAdmin: user?.platformRole === "ADMIN",
      isLoading,
      sessionEnd,
      clearSessionEnd,
      terminateSession,
      login,
      logout,
    }),
    [user, isOfflineSession, isLoading, sessionEnd, clearSessionEnd, terminateSession, login, logout],
  );

  return (
    <AuthContext.Provider value={value}>
      {children}
      <AccountNotices userId={user?.id} isOfflineSession={isOfflineSession} />
      <ConfirmDialog
        open={discard !== null}
        title="Log out and delete unsynced work?"
        confirmLabel="Log out and delete"
        danger
        onConfirm={() => discard?.answer(true)}
        onCancel={() => discard?.answer(false)}
      >
        {discard && (discard.count === 1
          ? "1 item saved on this device has not reached the server. It will be permanently lost if you log out now."
          : `${discard.count} items saved on this device have not reached the server. They will be permanently lost if you log out now.`)}
      </ConfirmDialog>
    </AuthContext.Provider>
  );
};

import { createContext } from "react";
import type { ProfileResponse } from "./services/authService";
import type { SessionEndReason } from "./services/session";

// Kept apart from Context.tsx: react-refresh needs component files to export only components,
// so the context object and its type live in a plain .ts module.
export interface AuthContextType {
  /** Profile from GET /auth/me, or null for a guest. */
  user: ProfileResponse | null;
  isAuthenticated: boolean;
  /** True when the app was reopened offline: only content saved on this device is reachable. */
  isOfflineSession: boolean;
  /** True only when /auth/me reports platformRole ADMIN; never inferred from the UI. */
  isAdmin: boolean;
  /** True while the stored session is being restored on first load. */
  isLoading: boolean;
  /** Why the session ended during use (refresh refused); cleared once shown and on login/logout. */
  sessionEnd: SessionEndReason | null;
  clearSessionEnd: () => void;
  /**
   * Ends the local session on purpose for `reason` (e.g. after a password change revoked it):
   * clears tokens and the user, and lets RequireAuth send the visitor to the login page with that reason.
   */
  terminateSession: (reason: SessionEndReason) => Promise<void>;
  /** With `adminOnly`, an account without the ADMIN role is signed out again and NOT_ADMIN_ACCOUNT is thrown. */
  login: (identifier: string, password: string, options?: { adminOnly?: boolean }) => Promise<ProfileResponse>;
  /** `beforeSignOut` runs once the logout can no longer be cancelled, while the user is still signed in. */
  logout: (beforeSignOut?: () => void) => Promise<void>;
}

export const AuthContext = createContext<AuthContextType | null>(null);

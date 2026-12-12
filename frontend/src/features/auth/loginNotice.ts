import type { SessionEndReason } from "../../services/session";

// What the login page receives through react-router navigation state (like a typed context value
// passed along with a redirect). `from` is the page to return to; `notice` explains why the visitor
// is here.

export type LoginNotice = SessionEndReason | "password-reset";

export interface LoginState {
  from?: string;
  notice?: LoginNotice;
}

// "locked" and "expired" are deliberately separate: logging in again cannot fix a locked account.
export const LOGIN_NOTICES: Record<LoginNotice, string> = {
  expired: "Your session has ended. Please log in again.",
  locked: "Your account is locked. Contact an administrator.",
  "password-changed": "Your password was changed. Please log in with your new password.",
  "password-reset": "Your password was reset. Please log in with your new password.",
};

// Navigation state is not validated by the router, so narrow it before use.
export const readLoginState = (state: unknown): LoginState => {
  if (typeof state !== "object" || state === null) return {};
  const { from, notice } = state as Record<string, unknown>;
  return {
    from: typeof from === "string" ? from : undefined,
    notice:
      typeof notice === "string" && notice in LOGIN_NOTICES ? (notice as LoginNotice) : undefined,
  };
};

// Tiny publish/subscribe channel for "the session ended".
// api.ts runs outside React and cannot call setState or useNavigate, so it emits here and the
// AuthProvider listens. Think of it as a Go channel with one producer and one consumer.

/**
 * Why the session ended. The cases need different wording and a different next step: "locked"
 * cannot be fixed by logging in again, "expired" can, and "password-changed" is the app's own doing
 * (the backend revokes every session when the password changes).
 */
export type SessionEndReason = "expired" | "locked" | "password-changed";

type Listener = (reason: SessionEndReason) => void;

const listeners = new Set<Listener>();

/** Subscribe to session expiry. Returns the unsubscribe function (use it as the effect cleanup). */
export const onSessionExpired = (listener: Listener): (() => void) => {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
};

/** Called by the API layer after a refresh was rejected and the tokens were cleared. */
export const emitSessionExpired = (reason: SessionEndReason): void => {
  listeners.forEach((listener) => listener(reason));
};

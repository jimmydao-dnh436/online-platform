import { useCallback, useRef, useState } from "react";

/**
 * Runs an async action at most once at a time. A ref (not state) is the guard because two clicks can
 * arrive before React re-renders with `busy = true`; the ref closes that window, like a mutex.
 * `busy` is for the UI (disable buttons); the action handles its own errors.
 */
export const useGuardedAction = () => {
  const [busy, setBusy] = useState(false);
  const locked = useRef(false);

  const run = useCallback(async (action: () => Promise<void>): Promise<void> => {
    if (locked.current) return;
    locked.current = true;
    setBusy(true);
    try {
      await action();
    } finally {
      locked.current = false;
      setBusy(false);
    }
  }, []);

  return { busy, run };
};

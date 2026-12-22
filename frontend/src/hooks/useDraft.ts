import { useState } from "react";

/** Prefix of unsent text kept for this tab; an explicit logout removes every key that starts with it. */
export const COMMUNITY_DRAFT_PREFIX = "community-draft:";

/**
 * Text that survives a failed send, a reload or leaving the page, until it is cleared. The key holds
 * the account id, so another account on the same tab never sees it. The caller keys its component by
 * `name`, because the stored value is read once.
 */
export const useDraft = (userId: string | undefined, name: string, initial = "") => {
  const key = `${COMMUNITY_DRAFT_PREFIX}${userId ?? "guest"}:${name}`;
  const [value, setValue] = useState(() => sessionStorage.getItem(key) ?? initial);

  const change = (next: string) => {
    setValue(next);
    if (next === initial) sessionStorage.removeItem(key);
    else sessionStorage.setItem(key, next);
  };

  const clear = () => {
    sessionStorage.removeItem(key);
    setValue(initial);
  };

  return [value, change, clear] as const;
};

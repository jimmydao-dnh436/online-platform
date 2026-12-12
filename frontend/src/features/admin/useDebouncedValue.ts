import { useEffect, useState } from "react";

/**
 * Returns `value` after it has stopped changing for `delayMs`. Search boxes use it so typing does
 * not fire one request per keystroke (like debouncing a handler in a Go HTTP client loop).
 */
export const useDebouncedValue = <T>(value: T, delayMs = 400): T => {
  const [debounced, setDebounced] = useState(value);

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(value), delayMs);
    return () => window.clearTimeout(timer);
  }, [value, delayMs]);

  return debounced;
};

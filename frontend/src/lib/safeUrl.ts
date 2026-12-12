// Longest URL accepted; matches the backend limit for stored links.
const MAX_URL_LENGTH = 2048;

/**
 * Returns the URL only when it is an absolute http/https link with a host and without user info;
 * otherwise null. Course and lesson data is written by instructors, so a `javascript:` or `data:`
 * value (or a `https://user:pass@host` link used for phishing) must never reach an `href` or `src`.
 * It is the single implementation for the catalog, learning and instructor features.
 */
export const safeHttpUrl = (value: string | null | undefined): string | null => {
  if (!value || value.length > MAX_URL_LENGTH) return null;
  try {
    const url = new URL(value);
    const httpScheme = url.protocol === "http:" || url.protocol === "https:";
    if (!httpScheme || !url.hostname || url.username || url.password) return null;
    return url.href;
  } catch {
    return null;
  }
};

import { ApiError, errorMessage } from "../../services/errors";

const dateTimeFormat = new Intl.DateTimeFormat(undefined, {
  dateStyle: "medium",
  timeStyle: "short",
});

/**
 * Renders an ISO-8601 instant in the viewer's own locale and time zone. The backend always sends
 * UTC instants; `undefined` as the locale makes Intl use the browser's time zone and language.
 */
export const formatDateTime = (value: string | null | undefined): string => {
  if (!value) return "-";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : dateTimeFormat.format(date);
};

/** Backend rates are fractions in [0, 1]; the UI shows percentages. */
export const formatRate = (fraction: number): string =>
  `${Math.round(fraction * 100)}%`;

/** First 8 characters of a UUID: enough to tell rows apart without flooding a table cell. */
export const shortId = (id: string | null | undefined): string =>
  id ? id.slice(0, 8) : "-";

/**
 * Message for any admin API failure. A 403 without a known code (a bare Spring Security answer)
 * would otherwise show the raw status text, so it gets the same friendly wording as ACCESS_DENIED.
 */
export const adminErrorMessage = (err: unknown): string => {
  if (err instanceof ApiError && err.status === 403 && !err.code) {
    return "You do not have permission to do this.";
  }
  return errorMessage(err);
};

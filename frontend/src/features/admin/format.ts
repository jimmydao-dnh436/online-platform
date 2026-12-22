import { ApiError, errorMessage } from "../../services/errors";

export { formatDateTime } from "../../lib/format";

/** Backend rates are fractions in [0, 1]; the UI shows percentages. */
export const formatRate = (fraction: number): string =>
  `${Math.round(fraction * 100)}%`;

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

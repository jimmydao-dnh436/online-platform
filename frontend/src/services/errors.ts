// Error model shared by every API call.
// The backend answers failures with RFC 9457 Problem Details plus a machine-readable `code`
// (and an `errors` map for validation failures). This file turns that into one exception type,
// the same way a Go service would wrap a failed HTTP call in a typed error value.
// It has no imports on purpose, so authService.ts and api.ts can both use it without a cycle.

export type FieldErrors = Record<string, string>;

export class ApiError extends Error {
  // `erasableSyntaxOnly` forbids constructor parameter properties, so fields are declared explicitly.
  readonly status: number;
  readonly code: string | undefined;
  readonly detail: string;
  readonly fieldErrors: FieldErrors;
  readonly correlationId: string | undefined;

  constructor(init: {
    status: number;
    code?: string;
    detail: string;
    fieldErrors?: FieldErrors;
    correlationId?: string;
  }) {
    super(init.detail);
    this.name = "ApiError";
    this.status = init.status;
    this.code = init.code;
    this.detail = init.detail;
    this.fieldErrors = init.fieldErrors ?? {};
    this.correlationId = init.correlationId;
  }
}

export const NETWORK_ERROR = "NETWORK_ERROR";

/** True when `err` is an ApiError carrying exactly this backend error code. */
export const isCode = (err: unknown, code: string): err is ApiError =>
  err instanceof ApiError && err.code === code;

/** Error raised when the request never produced an HTTP response (offline, DNS, CORS, refused). */
export const networkError = (): ApiError =>
  new ApiError({
    status: 0,
    code: NETWORK_ERROR,
    detail: "Could not reach the server.",
  });

// Headers a gateway or the backend may use to correlate a failed request with server logs.
const CORRELATION_HEADERS = ["X-Correlation-Id", "X-Request-Id"];

const asString = (value: unknown): string | undefined =>
  typeof value === "string" && value.trim() !== "" ? value : undefined;

// Keeps only string values: the `errors` map is untrusted input and is rendered in the UI.
const asFieldErrors = (value: unknown): FieldErrors => {
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    return {};
  }
  const result: FieldErrors = {};
  for (const [field, message] of Object.entries(value)) {
    if (typeof message === "string") {
      result[field] = message;
    }
  }
  return result;
};

/**
 * Builds an ApiError from a failed response. Never throws: an empty body (Spring Security answers a
 * plain 401 with no body), HTML from a proxy, or a truncated body must not hide the real status.
 */
export const readApiError = async (response: Response): Promise<ApiError> => {
  let body: unknown;
  try {
    const text = await response.text();
    body = text ? JSON.parse(text) : undefined;
  } catch {
    body = undefined;
  }

  const problem =
    typeof body === "object" && body !== null
      ? (body as Record<string, unknown>)
      : {};

  const headerId = CORRELATION_HEADERS.map((name) =>
    response.headers.get(name),
  ).find((value) => value);

  return new ApiError({
    status: response.status,
    code: asString(problem.code),
    detail:
      asString(problem.detail) ??
      asString(problem.title) ??
      (response.statusText || `Request failed (HTTP ${response.status}).`),
    fieldErrors: asFieldErrors(problem.errors),
    correlationId: asString(problem.correlationId) ?? headerId ?? undefined,
  });
};

// Friendly sentences per backend code. Codes were checked against the backend
// (course/learning/interaction/admin *Errors, AccountStateFilter, RateLimitFilter,
// ProblemAccessDeniedHandler, CurrentUserProvider, AssessmentExecutionService).
const MESSAGES: Record<string, string> = {
  ACCESS_DENIED: "You do not have permission to do this.",
  ADMIN_ONLY: "Only an administrator can do this.",
  STUDY_FORBIDDEN: "You cannot study this course right now.",
  NOT_ENROLLED: "You need to enrol in this course first.",
  COURSE_CONTENT_LOCKED: "This content is locked. Enrol in the course to open it.",
  COURSE_VERSION_CONFLICT:
    "The course was changed by someone else. Reload it and try again.",
  COURSE_HIDDEN_BY_ADMIN: "This course was hidden by an administrator.",
  COURSE_NOT_HIDDEN_BY_ADMIN: "This course is not hidden by an administrator.",
  TEAM_USER_NOT_AVAILABLE: "This user cannot be added to the course team.",
  CONCURRENT_UPDATE:
    "The data was changed by another request. Reload and try again.",
  ATTEMPT_EXPIRED: "This attempt has expired and can no longer be submitted.",
  ALREADY_REPORTED: "You have already reported this content.",
  REPORT_ALREADY_RESOLVED: "This report has already been resolved.",
  RATE_LIMIT_EXCEEDED: "Too many attempts. Please wait a minute and try again.",
  TOKEN_REVOKED: "Your session is no longer valid. Please log in again.",
  ACCOUNT_LOCKED: "Your account is locked. Contact an administrator.",
  NETWORK_ERROR:
    "Could not reach the server. Check your connection and try again.",
};

const GENERIC_MESSAGE = "Something went wrong. Please try again.";

/** Joins the per-field validation messages into one readable sentence. */
const describeFieldErrors = (fieldErrors: FieldErrors): string =>
  Object.entries(fieldErrors)
    .map(([field, message]) => `${field}: ${message}`)
    .join("; ");

/**
 * Message safe to show to a user. Known codes get a fixed sentence; VALIDATION_ERROR lists the
 * fields; anything else falls back to the server `detail` (not for 5xx, where the detail may be
 * an internal message).
 */
export const errorMessage = (err: unknown): string => {
  if (!(err instanceof ApiError)) {
    return err instanceof Error && err.message ? err.message : GENERIC_MESSAGE;
  }

  if (err.code === "VALIDATION_ERROR") {
    const fields = describeFieldErrors(err.fieldErrors);
    return fields ? `Please check the form. ${fields}` : err.detail;
  }

  if (err.code && MESSAGES[err.code]) {
    return MESSAGES[err.code];
  }

  if (err.status >= 500) {
    return "The server had a problem. Please try again later.";
  }

  return err.detail || GENERIC_MESSAGE;
};

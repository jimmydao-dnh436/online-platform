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

// Friendly sentences per backend code. The server `detail`, field names and codes are written for
// developers, so none of them is ever shown; a code without a sentence here is worded by its status.
const MESSAGES: Record<string, string> = {
  // Account and session
  ACCESS_DENIED: "You do not have permission to do this.",
  ADMIN_ONLY: "Only an administrator can do this.",
  NOT_ADMIN_ACCOUNT: "This account is not an administrator. Go back and choose Learner.",
  UNAUTHENTICATED: "Please log in to continue.",
  INVALID_CREDENTIALS: "The username, email or password is incorrect.",
  INVALID_REFRESH_TOKEN: "Your session has ended. Please log in again.",
  TOKEN_REVOKED: "Your session is no longer valid. Please log in again.",
  ACCOUNT_LOCKED: "Your account is locked. Contact an administrator.",
  SAME_PASSWORD: "The new password must differ from the current one.",
  INVALID_RESET_TOKEN: "This reset link is invalid, expired or already used. Request a new one.",
  USERNAME_ALREADY_EXISTS: "This username is already taken.",
  EMAIL_ALREADY_EXISTS: "This email is already registered.",
  USER_NOT_FOUND: "This account no longer exists.",
  CANNOT_LOCK_SELF: "You cannot lock your own account.",
  CANNOT_LOCK_ADMIN: "Administrator accounts cannot be locked.",
  RATE_LIMIT_EXCEEDED: "Too many attempts. Please wait a minute and try again.",
  PREFERENCES_REVISION_CONFLICT: "Your settings were changed on another device. Reload the page and try again.",
  // Courses and study
  STUDY_FORBIDDEN: "You cannot study this course right now.",
  NOT_ENROLLED: "You need to enrol in this course first.",
  ENROLMENT_NOT_FOUND: "You are not enrolled in this course.",
  COURSE_NOT_FOUND: "This course does not exist or is no longer available.",
  COURSE_NOT_AVAILABLE: "This course is not available right now.",
  COURSE_NOT_PUBLISHED: "This course is not published.",
  COURSE_CONTENT_LOCKED: "This content is locked. Enrol in the course to open it.",
  COURSE_VERSION_CONFLICT: "The course was changed by someone else. Reload it and try again.",
  COURSE_HIDDEN_BY_ADMIN: "This course was hidden by an administrator.",
  COURSE_NOT_HIDDEN_BY_ADMIN: "This course is not hidden by an administrator.",
  INVALID_VISIBILITY_CHANGE: "The visibility of this course cannot be changed that way right now.",
  CATEGORY_NOT_FOUND: "This category is not available any more.",
  ALREADY_ENROLLED: "You are already enrolled in this course.",
  NOT_COURSE_TEAM: "Only the course team can see this.",
  LESSON_NOT_FOUND: "This lesson is no longer part of the course.",
  TEAM_USER_NOT_AVAILABLE: "This user cannot be added to the course team.",
  TEAM_USER_ENROLLED: "A learner of this course, including one who completed it, cannot be added as an assistant.",
  COURSE_TEAM_CANNOT_ENROL: "You teach or assist this course, so you cannot enrol in it as a learner.",
  COURSE_NOT_OPEN_FOR_ENROLMENT: "This course is not open for enrolment right now.",
  LESSON_LOCKED: "This lesson is locked. Complete the previous lessons first.",
  // Assessments
  ASSESSMENT_FORBIDDEN: "You do not have access to this assessment.",
  ASSESSMENT_NOT_FOUND: "This assessment no longer exists.",
  ASSESSMENT_NOT_PUBLISHED: "This assessment is not published yet.",
  ASSESSMENT_LOCKED: "This assessment is published, so it can no longer be changed.",
  EMPTY_ASSESSMENT: "Add at least one question before publishing.",
  QUESTION_NOT_FOUND: "This question no longer exists. Reload the page.",
  DUPLICATE_QUESTION_ORDER: "Another question was added at the same time. Reload the page and try again.",
  INVALID_QUESTION: "The questions in this assessment changed. Reload the page and try again.",
  DUPLICATE_QUESTION_ANSWER: "The questions in this assessment changed. Reload the page and try again.",
  TOO_MANY_QUESTIONS: "One assessment can have at most 500 questions.",
  INVALID_QUESTION_OPTIONS: "Give at least two choices that are different from each other.",
  INVALID_CORRECT_ANSWER: "Select the correct answer from the choices.",
  TOTAL_POINTS_TOO_LARGE: "The total for one assessment cannot be more than 9999.99 points.",
  UNLIMITED_ATTEMPTS_NOT_ALLOWED: "A graded assessment needs a limit on the number of attempts.",
  MAX_ATTEMPTS_EXCEEDED: "You have used all your attempts for this assessment.",
  ATTEMPT_NOT_FOUND: "This attempt does not exist.",
  ATTEMPT_EXPIRED: "The time limit for this attempt has ended.",
  ATTEMPT_NOT_IN_PROGRESS: "This attempt has already been submitted.",
  ATTEMPT_NOT_SUBMITTED: "This attempt has not been submitted yet.",
  ATTEMPT_NOT_GRADABLE: "This attempt cannot be graded.",
  CANNOT_GRADE_OWN_ATTEMPT: "You cannot grade your own attempt. Another grader has to do it.",
  GRADE_VERSION_CONFLICT: "Someone else graded this attempt. Reload to see their grades.",
  NOT_AN_ESSAY_QUESTION: "Only essay answers are graded by hand.",
  SCORE_EXCEEDS_MAX: "The points are higher than the question allows.",
  FORBIDDEN_ATTEMPT: "This attempt belongs to someone else.",
  OFFLINE_GRADED_DOWNLOAD_FORBIDDEN: "Graded assessments cannot be saved for offline use.",
  // Discussion and reports
  DISCUSSION_FORBIDDEN: "You cannot take part in this discussion.",
  COMMENT_FORBIDDEN: "You cannot change this comment.",
  COMMENT_NOT_FOUND: "This comment no longer exists.",
  COURSE_HIDDEN: "This course is hidden, so nothing new can be posted to it.",
  NOTIFICATION_NOT_FOUND: "This notification no longer exists. Reload the page.",
  DEADLINE_TOO_SOON: "That due time is too soon for learners to be reminded. Choose a later time.",
  DEADLINE_REMINDER_NOT_FOUND: "This reminder no longer exists. Reload the page.",
  DEADLINE_REMINDER_ALREADY_SENT: "Learners were already reminded, so this deadline can no longer be changed or deleted.",
  CANNOT_REPORT_OWN_COMMENT: "You cannot report your own comment.",
  ALREADY_REPORTED: "You have already reported this content.",
  REPORT_ALREADY_RESOLVED: "This report has already been handled.",
  // General
  CONCURRENT_UPDATE: "The data was changed by another request. Reload and try again.",
  NETWORK_ERROR: "Could not reach the server. Check your connection and try again.",
};

const STATUS_MESSAGES: Record<number, string> = {
  400: "The request could not be processed. Check what you entered and try again.",
  401: "Please log in again.",
  403: "You do not have permission to do this.",
  404: "We could not find what you were looking for. It may have been removed.",
  409: "This could not be saved because something changed in the meantime. Reload the page and try again.",
  413: "That is too large to send.",
  429: "Too many attempts. Please wait a minute and try again.",
};

const GENERIC_MESSAGE = "Something went wrong. Please try again.";

// Request fields by the name a person sees on the form. An unlisted field is left unnamed.
const FIELD_LABELS: Record<string, string> = {
  username: "Username",
  email: "Email",
  password: "Password",
  newPassword: "New password",
  currentPassword: "Current password",
  displayName: "Display name",
  title: "Title",
  subtitle: "Subtitle",
  description: "Description",
  requirements: "Requirements",
  thumbnailUrl: "Thumbnail link",
  categoryId: "Category",
  level: "Level",
  content: "Text",
  contentUrl: "Material link",
  durationSeconds: "Length",
  userId: "Account ID",
  timeLimitMinutes: "Time limit",
  maxAttempts: "Attempts",
  points: "Points",
  correctAnswer: "Correct answer",
  optionsJson: "Choices",
  reason: "Reason",
  note: "Note",
  dueAt: "Due time",
};

/** Joins the per-field validation messages into readable sentences. */
const describeFieldErrors = (fieldErrors: FieldErrors): string =>
  Object.entries(fieldErrors)
    .map(([field, message]) => {
      const text = message.replace(/\.$/, "");
      const label = FIELD_LABELS[field];
      return label ? `${label}: ${text}.` : `${text.charAt(0).toUpperCase()}${text.slice(1)}.`;
    })
    .join(" ");

/**
 * Message safe to show to a user: a fixed sentence for a known code, the field messages for
 * VALIDATION_ERROR, otherwise a sentence for the HTTP status.
 */
export const errorMessage = (err: unknown): string => {
  if (!(err instanceof ApiError)) return GENERIC_MESSAGE;

  if (err.code === "VALIDATION_ERROR") {
    const fields = describeFieldErrors(err.fieldErrors);
    return fields ? `Please check the form. ${fields}` : STATUS_MESSAGES[400];
  }

  if (err.code && MESSAGES[err.code]) return MESSAGES[err.code];
  if (err.status >= 500) return "The server had a problem. Please try again later.";
  return STATUS_MESSAGES[err.status] ?? GENERIC_MESSAGE;
};

import { ApiError, errorMessage, isCode } from "../../services/errors";

// Messages for codes that errors.ts does not know, or words differently for authors. Checked against
// CourseErrors.java and LearningErrors.java. Anything else falls back to the shared errorMessage().
const INSTRUCTOR_MESSAGES: Record<string, string> = {
  COURSE_FORBIDDEN: "Only the course owner can do this.",
  ACCESS_DENIED: "Only the course owner can do this.",
  NOT_COURSE_TEAM: "Only the course team can see this.",
  COURSE_NOT_FOUND: "This course does not exist.",
  SECTION_NOT_FOUND: "This module no longer exists. Reload the content.",
  LESSON_NOT_FOUND: "This lesson no longer exists. Reload the content.",
  COURSE_CONTENT_LOCKED:
    "Modules and lessons can only be changed while the course is a draft.",
  COURSE_VERSION_CONFLICT: "This course was changed elsewhere.",
  COURSE_NOT_READY_TO_PUBLISH:
    "Add at least one module and one lesson with material before publishing.",
  COURSE_HIDDEN_BY_ADMIN:
    "An administrator hid this course. Only an administrator can make it visible again.",
  INVALID_VISIBILITY_CHANGE: "This visibility change is not allowed for the current status.",
  SLUG_CONFLICT: "Another course was created with the same address at the same time. Please try again.",
  SECTION_NOT_EMPTY: "Delete the lessons of this module first.",
  COURSE_TEAM_MEMBER_NOT_FOUND: "This person is not on the team any more. Reload the team.",
  COURSE_TEAM_MEMBER_EXISTS: "This user is already a teaching assistant of the course.",
  CANNOT_ADD_OWNER: "That is the course owner, who is already part of the team.",
  CANNOT_REMOVE_OWNER: "The course owner cannot be removed from the team.",
  CANNOT_CHANGE_OWNER_PERMISSION: "The course owner always has grading permission.",
  COURSE_TEAM_LIMIT_REACHED: "The team has reached the maximum number of teaching assistants.",
  TEAM_USER_NOT_AVAILABLE:
    "No active account matches this email or username. An email must match exactly, including capital letters.",
  TEAM_USER_ENROLLED:
    "A learner of this course, including one who completed it, cannot be added as an assistant.",
  CATEGORY_NOT_FOUND: "The selected category is not available. Pick another one.",
};

/** Message for an author-facing failure; never exposes server internals. */
export const instructorErrorMessage = (err: unknown): string => {
  if (err instanceof ApiError && err.code && err.code !== "VALIDATION_ERROR") {
    // A 5xx must stay generic even if it carried a code.
    if (err.status < 500 && INSTRUCTOR_MESSAGES[err.code]) {
      return INSTRUCTOR_MESSAGES[err.code];
    }
  }
  return errorMessage(err);
};

/** True for the "someone else saved first" conflict that needs a reload instead of a retry. */
export const isVersionConflict = (err: unknown): boolean =>
  isCode(err, "COURSE_VERSION_CONFLICT");

/** True for an authorisation failure on a course (owner-only operations). */
export const isForbidden = (err: unknown): boolean =>
  err instanceof ApiError && err.status === 403;

/** Field-level validation messages sent by the server (empty when none). */
export const fieldErrorsOf = (err: unknown): Record<string, string> =>
  err instanceof ApiError ? err.fieldErrors : {};

export { formatDate, formatDateTime, formatDuration } from "../../lib/format";

// Tailwind classes shared by the plain form controls of this feature.
export const INPUT_CLASS =
  "mt-1 block w-full rounded-lg border border-gray-300 bg-white px-3 py-2 text-base text-gray-900 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 disabled:bg-gray-100";

/** Moves item `index` by `delta` positions and returns a new array (or the same one at the edge). */
export const moveItem = <T>(items: T[], index: number, delta: -1 | 1): T[] => {
  const target = index + delta;
  if (target < 0 || target >= items.length) return items;
  const next = [...items];
  [next[index], next[target]] = [next[target], next[index]];
  return next;
};

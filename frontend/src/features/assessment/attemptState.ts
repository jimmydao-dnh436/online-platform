/**
 * What the assessment list already knows and the attempt and result screens cannot ask the API for. It travels in the
 * navigation state (kept by the browser across a reload); every field is optional, so a direct link still works.
 */
export interface AttemptState {
  courseId?: string;
  title?: string;
  maxAttempts?: number | null;
}

export const readAttemptState = (state: unknown): AttemptState =>
  typeof state === "object" && state !== null ? (state as AttemptState) : {};

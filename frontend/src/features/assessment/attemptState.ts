/**
 * What the screen before already knows and the attempt and result screens cannot ask the API for. It travels in the
 * navigation state (kept by the browser across a reload); it is optional, so a direct link still works.
 */
export interface AttemptState {
  maxAttempts?: number | null;
}

export const readAttemptState = (state: unknown): AttemptState =>
  typeof state === "object" && state !== null ? (state as AttemptState) : {};

import { formatDuration } from "../../lib/format";
import { ApiError, errorMessage } from "../../services/errors";

/** Value of a datetime-local input: the viewer's time, to the minute. */
export const toLocalInput = (date: Date): string => {
  const two = (n: number) => String(n).padStart(2, "0");
  return `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())}T${two(date.getHours())}:${two(date.getMinutes())}`;
};

/** The server says how far ahead a due time must be: "must be more than 3600 seconds from now". */
export const reminderErrorMessage = (err: unknown): string => {
  if (!(err instanceof ApiError) || !err.fieldErrors.dueAt) return errorMessage(err);
  const lead = formatDuration(Number(/\d+/.exec(err.fieldErrors.dueAt)?.[0]));
  return lead
    ? `That due time is too soon for learners to be reminded. Choose a time more than ${lead} from now.`
    : "Choose a due time in the future.";
};

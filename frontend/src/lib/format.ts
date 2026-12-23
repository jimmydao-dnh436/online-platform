// One place for how dates, durations, points and counts are written in the UI.
// Dates are shown in the viewer's time zone, always in the same English style ("12 Dec 2026, 14:05").

const DATE = new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric" });
const DATE_TIME = new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" });
const NUMBER = new Intl.NumberFormat("en-GB", { maximumFractionDigits: 2 });

const formatWith = (format: Intl.DateTimeFormat, iso: string | null | undefined, missing: string): string => {
  if (!iso) return missing;
  const date = new Date(iso);
  return Number.isNaN(date.getTime()) ? missing : format.format(date);
};

/** "12 Dec 2026"; `missing` is the wording for an absent value ("Not yet", "Never"...). */
export const formatDate = (iso: string | null | undefined, missing = "Not available"): string =>
  formatWith(DATE, iso, missing);

/** "12 Dec 2026, 14:05". */
export const formatDateTime = (iso: string | null | undefined, missing = "Not available"): string =>
  formatWith(DATE_TIME, iso, missing);

/** "45s", "12m" or "1h 05m"; empty string when the length is unknown, so it can be left out of a line. */
export const formatDuration = (seconds: number | null | undefined): string => {
  if (seconds === null || seconds === undefined || seconds <= 0) return "";
  if (seconds < 60) return `${seconds}s`;
  const minutes = Math.round(seconds / 60);
  if (minutes < 60) return `${minutes}m`;
  return `${Math.floor(minutes / 60)}h ${String(minutes % 60).padStart(2, "0")}m`;
};

/** Running clock: "4:05", or "1:02:05" from one hour up. */
export const formatCountdown = (seconds: number): string => {
  const hours = Math.floor(seconds / 3600);
  const minutes = Math.floor((seconds % 3600) / 60);
  const rest = String(seconds % 60).padStart(2, "0");
  return hours > 0 ? `${hours}:${String(minutes).padStart(2, "0")}:${rest}` : `${minutes}:${rest}`;
};

/** At most two decimals: 8, 8.5, 8.25. */
export const formatNumber = (value: number): string => NUMBER.format(value);

/** "1 lesson", "3 lessons". */
export const plural = (count: number, one: string, many = `${one}s`): string =>
  `${formatNumber(count)} ${count === 1 ? one : many}`;

/** "1 point", "2.5 points". */
export const formatPoints = (points: number): string => plural(points, "point");

/** "8 / 10 points". */
export const formatScore = (earned: number, max: number): string =>
  `${formatNumber(earned)} / ${formatNumber(max)} points`;

/** "An Tran (@antran)". Both are null when the account was deleted. */
export const formatPerson = (displayName: string | null | undefined, username: string | null | undefined, missing = "Deleted account"): string => {
  if (displayName && username) return `${displayName} (@${username})`;
  return displayName || (username ? `@${username}` : missing);
};

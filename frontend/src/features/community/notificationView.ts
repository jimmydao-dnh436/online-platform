import { formatDateTime } from "../../lib/format";

const COURSE_PATH = /^\/courses\/([^/]+)\/(announcements|deadlines|lessons\/[^/]+\/discussion)$/;
const ISO_INSTANT = /\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?(?:Z|[+-]\d{2}:\d{2})/g;

export interface NotificationTarget {
  to: string;
  label: string;
  courseId: string;
}

/**
 * The screen a notification leads to. Only the link shapes the backend writes are followed; anything
 * else gets no link, so a stored value can never send the user to an arbitrary address. There is no
 * learner endpoint for deadlines, so a deadline reminder opens the course itself.
 */
export const notificationTarget = (link: string | null): NotificationTarget | null => {
  const match = link ? COURSE_PATH.exec(link) : null;
  if (!link || !match) return null;
  const [, courseId, page] = match;
  if (page === "deadlines") return { to: `/learn/${courseId}`, label: "Open course", courseId };
  return { to: link, label: page === "announcements" ? "View announcements" : "View discussion", courseId };
};

/** The server writes times as raw instants ("Due at 2026-12-25T10:00:00Z"). */
export const readableMessage = (message: string): string => message.replace(ISO_INSTANT, (iso) => formatDateTime(iso, iso));

/** Tells the navbar bell that notifications were read, so it counts again. */
export const NOTIFICATIONS_CHANGED = "notifications-changed";

export const notificationsChanged = () => window.dispatchEvent(new Event(NOTIFICATIONS_CHANGED));

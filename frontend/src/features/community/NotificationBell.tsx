import { useEffect, useState } from "react";
import { NavLink, useLocation } from "react-router-dom";
import { Bell } from "lucide-react";
import { useOnline } from "../../hooks/useOnline";
import { getUnreadCount } from "../../services/communityService";
import { useAuth } from "../../useAuth";
import { NOTIFICATIONS_CHANGED } from "./notificationEvents";

const REFRESH_MS = 60_000;

/** Link to the notifications with the unread count. Mount it with `key={user.id}`. */
const NotificationBell = () => {
  const { isOfflineSession } = useAuth();
  const online = useOnline();
  const { pathname } = useLocation();
  const [count, setCount] = useState(0);
  const connected = online && !isOfflineSession;

  useEffect(() => {
    if (!connected) return;
    const controller = new AbortController();
    // The badge is a hint: a failed count keeps the last one instead of interrupting the page.
    const read = () => {
      getUnreadCount(controller.signal).then(
        (result) => setCount(Number(result?.count) || 0),
        () => undefined,
      );
    };
    read();
    const timer = window.setInterval(read, REFRESH_MS);
    window.addEventListener("focus", read);
    window.addEventListener(NOTIFICATIONS_CHANGED, read);
    return () => {
      controller.abort();
      window.clearInterval(timer);
      window.removeEventListener("focus", read);
      window.removeEventListener(NOTIFICATIONS_CHANGED, read);
    };
  }, [connected, pathname]);

  const unread = connected ? count : 0;
  return (
    <NavLink
      to="/notifications"
      aria-label={unread > 0 ? `Notifications, ${unread} unread` : "Notifications"}
      className="relative rounded-lg p-2 text-gray-700 hover:bg-gray-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600"
    >
      <Bell size={22} aria-hidden="true" />
      {unread > 0 && (
        <span aria-hidden="true" className="absolute -right-1 -top-1 min-w-5 rounded-full bg-red-700 px-1 text-center text-xs font-semibold leading-5 text-white">
          {unread > 99 ? "99+" : unread}
        </span>
      )}
    </NavLink>
  );
};

export default NotificationBell;

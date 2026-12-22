import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import { useOnline } from "../../hooks/useOnline";
import { formatDateTime } from "../../lib/format";
import { listNotifications, markAllNotificationsRead, markNotificationRead, type Notification } from "../../services/communityService";
import { errorMessage } from "../../services/errors";
import { listMyCourses } from "../../services/learningService";
import { useAuth } from "../../useAuth";
import NeedsConnection from "./NeedsConnection";
import { notificationsChanged } from "./notificationEvents";
import { notificationTarget, readableMessage } from "./notificationView";

/** Course titles of the learner, to say which course a row is about. Missing titles are just left out. */
const loadCourseTitles = async (signal: AbortSignal) => {
  const pages = await Promise.all(
    (["ACTIVE", "COMPLETED"] as const).map((status) => listMyCourses({ status, size: 50 }, signal)),
  );
  return new Map(pages.flatMap((page) => page.content.map((course) => [course.courseId, course.courseTitle] as const)));
};

const NotificationList = () => {
  const toast = useToast();
  const [params, setParams] = useSearchParams();
  const unreadOnly = params.get("show") === "unread";
  const [page, setPage] = useState(0);
  const [busy, setBusy] = useState(false);
  const list = useAsync((signal) => listNotifications({ unreadOnly, page, size: 20 }, signal), [unreadOnly, page], { keepPreviousData: true });
  const titles = useAsync(loadCourseTitles, []);
  const data = list.data;
  // Removing the last row of a later page leaves it empty: go back one.
  if (!list.loading && data && data.content.length === 0 && page > 0) setPage(page - 1);

  const select = (unread: boolean) => {
    setPage(0);
    setParams(unread ? { show: "unread" } : {}, { replace: true });
  };

  const run = async (action: () => Promise<unknown>) => {
    setBusy(true);
    try {
      await action();
      notificationsChanged();
      list.reload();
    } catch (err) {
      toast.show(errorMessage(err), "error");
    } finally {
      setBusy(false);
    }
  };

  // Following the link also reads it; the navigation does not wait, and a failure just leaves it unread.
  const openItem = (item: Notification) => {
    if (!item.readAt) void markNotificationRead(item.id).then(notificationsChanged, () => undefined);
  };

  return (
    <>
      <div className="mt-5 flex flex-wrap items-center justify-between gap-3">
        <div role="group" aria-label="Filter notifications" className="flex gap-2">
          {[false, true].map((unread) => (
            <Button key={String(unread)} size="sm" variant={unread === unreadOnly ? "primary" : "secondary"} aria-pressed={unread === unreadOnly} onClick={() => select(unread)}>
              {unread ? "Unread" : "All"}
            </Button>
          ))}
        </div>
        <Button size="sm" variant="secondary" disabled={busy} onClick={() => void run(markAllNotificationsRead)}>
          Mark all as read
        </Button>
      </div>

      <div className="mt-5 space-y-4" aria-live="polite">
        {list.loading && !data && <Spinner label="Loading notifications" />}
        {list.error !== undefined && <ErrorMessage error={list.error} onRetry={list.reload} />}
        {data && data.content.length === 0 && list.error === undefined && (
          <EmptyState
            title={unreadOnly ? "Nothing unread" : "No notifications yet"}
            description="Replies, announcements and deadline reminders appear here."
          />
        )}
        {data && data.content.length > 0 && (
          <>
            <ul className="space-y-3">
              {data.content.map((item) => {
                const target = notificationTarget(item.link);
                const course = target && titles.data?.get(target.courseId);
                return (
                  <li key={item.id} className={`rounded-xl border p-4 ${item.readAt ? "border-gray-200 bg-white" : "border-blue-300 bg-blue-50"}`}>
                    <h2 className="break-words font-semibold text-gray-900">
                      {!item.readAt && <span className="mr-2 text-xs font-bold uppercase text-blue-800">New</span>}
                      {item.title}
                    </h2>
                    <p className="text-sm text-gray-600">
                      {course ? `${course} · ` : ""}
                      {formatDateTime(item.createdAt)}
                    </p>
                    <p className="mt-1 break-words text-gray-800">{readableMessage(item.message)}</p>
                    <div className="mt-2 flex flex-wrap items-center gap-3">
                      {target && (
                        <Link to={target.to} onClick={() => openItem(item)} className="text-sm font-semibold text-blue-700 underline">
                          {target.label}
                        </Link>
                      )}
                      {!item.readAt && (
                        <Button size="sm" variant="ghost" disabled={busy} aria-label={`Mark as read: ${item.title}`} onClick={() => void run(() => markNotificationRead(item.id))}>
                          Mark as read
                        </Button>
                      )}
                    </div>
                  </li>
                );
              })}
            </ul>
            <Pagination page={data.page} onChange={setPage} />
          </>
        )}
      </div>
    </>
  );
};

const NotificationsPage = () => {
  const { user, isOfflineSession } = useAuth();
  const online = useOnline();
  return (
    <div className="mx-auto w-full max-w-3xl px-4 sm:px-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-bold text-gray-900">Notifications</h1>
        <Link to="/notifications/settings" className="text-sm font-semibold text-blue-700 underline">Notification settings</Link>
      </div>
      {!online || isOfflineSession ? (
        <div className="mt-5"><NeedsConnection what="Notifications" /></div>
      ) : (
        <NotificationList key={user?.id} />
      )}
    </div>
  );
};

export default NotificationsPage;

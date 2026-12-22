import type { RouteObject } from "react-router-dom";
import AnnouncementsPage from "./AnnouncementsPage";
import DiscussionPage from "./DiscussionPage";
import NotificationSettingsPage from "./NotificationSettingsPage";
import NotificationsPage from "./NotificationsPage";

// Mount contract: under RequireAuth + AppLayout. The course paths are the ones the backend writes
// into notification links.
export const communityRoutes: RouteObject[] = [
  { path: "/notifications", element: <NotificationsPage /> },
  { path: "/notifications/settings", element: <NotificationSettingsPage /> },
  { path: "/courses/:courseId/announcements", element: <AnnouncementsPage /> },
  { path: "/courses/:courseId/lessons/:lessonId/discussion", element: <DiscussionPage /> },
];

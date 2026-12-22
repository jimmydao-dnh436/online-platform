// Interaction module API: lesson discussions, announcements, deadline reminders, notifications.
// Field names mirror the Java records under interaction/dto. None of these answers is cached on the
// device: every one of them needs a connection and belongs to the signed-in account only.

import { apiJson } from "./api";
import { toQuery, type Page, type PageParams } from "./pagination";

/** A visible comment. The API sends the author's account id only: no name and no role. */
export interface Comment {
  id: string;
  lessonId: string;
  parentId: string | null;
  authorId: string;
  content: string;
  edited: boolean;
  createdAt: string;
  updatedAt: string;
  /** Filled for root comments only (one level of nesting). */
  replies: Comment[];
}

export interface Announcement {
  id: string;
  courseId: string;
  authorId: string;
  title: string;
  content: string;
  createdAt: string;
}

export interface DeadlineReminder {
  id: string;
  courseId: string;
  title: string;
  dueAt: string;
  createdAt: string;
  /** Set once learners were reminded; from then on the reminder cannot be changed or deleted. */
  remindedAt: string | null;
}

export interface Notification {
  id: string;
  type: string;
  title: string;
  message: string;
  link: string | null;
  referenceId: string | null;
  createdAt: string;
  readAt: string | null;
}

export interface NotificationPreferences {
  deadlineReminders: boolean;
  courseAnnouncements: boolean;
  emailEnabled: boolean;
  updatedAt: string | null;
}

export type PreferenceName = "deadlineReminders" | "courseAnnouncements" | "emailEnabled";

export const COMMENT_MAX_LENGTH = 5000;
export const ANNOUNCEMENT_TITLE_MAX_LENGTH = 200;
export const ANNOUNCEMENT_MAX_LENGTH = 10000;
export const REMINDER_TITLE_MAX_LENGTH = 200;

const enc = encodeURIComponent;

// --- Discussion ------------------------------------------------------------------------------

const discussionUrl = (lessonId: string) => `/lessons/${enc(lessonId)}/discussion`;
const commentUrl = (commentId: string) => `/comments/${enc(commentId)}`;

/** Root comments, oldest first, each with all of its replies. */
export const listComments = (lessonId: string, params: PageParams, signal?: AbortSignal) =>
  apiJson<Page<Comment>>(`${discussionUrl(lessonId)}${toQuery({ ...params })}`, { signal });

export const postComment = (lessonId: string, content: string, parentCommentId?: string) =>
  apiJson<Comment>(discussionUrl(lessonId), { method: "POST", json: { content, parentCommentId } });

export const editComment = (commentId: string, content: string) =>
  apiJson<Comment>(commentUrl(commentId), { method: "PATCH", json: { content } });

export const deleteComment = (commentId: string) =>
  apiJson<void>(commentUrl(commentId), { method: "DELETE" });

export const reportComment = (commentId: string, reason: string) =>
  apiJson<unknown>(`${commentUrl(commentId)}/reports`, { method: "POST", json: { reason } });

// --- Announcements ---------------------------------------------------------------------------

export const listAnnouncements = (courseId: string, params: PageParams, signal?: AbortSignal) =>
  apiJson<Page<Announcement>>(`/courses/${enc(courseId)}/announcements${toQuery({ ...params })}`, { signal });

/** Course owner only. There is no edit or delete. */
export const publishAnnouncement = (courseId: string, input: { title: string; content: string }) =>
  apiJson<Announcement>(`/instructor/courses/${enc(courseId)}/announcements`, { method: "POST", json: input });

// --- Deadline reminders (course owner only) ---------------------------------------------------

const remindersUrl = (courseId: string) => `/instructor/courses/${enc(courseId)}/deadline-reminders`;

export const listReminders = (courseId: string, params: PageParams, signal?: AbortSignal) =>
  apiJson<Page<DeadlineReminder>>(`${remindersUrl(courseId)}${toQuery({ ...params })}`, { signal });

export const createReminder = (courseId: string, input: { title: string; dueAt: string }) =>
  apiJson<DeadlineReminder>(remindersUrl(courseId), { method: "POST", json: input });

/** An absent field keeps its value. */
export const updateReminder = (courseId: string, reminderId: string, input: { title?: string; dueAt?: string }) =>
  apiJson<DeadlineReminder>(`${remindersUrl(courseId)}/${enc(reminderId)}`, { method: "PATCH", json: input });

export const deleteReminder = (courseId: string, reminderId: string) =>
  apiJson<void>(`${remindersUrl(courseId)}/${enc(reminderId)}`, { method: "DELETE" });

// --- Notifications ---------------------------------------------------------------------------

export const listNotifications = (params: PageParams & { unreadOnly?: boolean }, signal?: AbortSignal) =>
  apiJson<Page<Notification>>(`/notifications${toQuery({ ...params })}`, { signal });

export const getUnreadCount = (signal?: AbortSignal) =>
  apiJson<{ count: number }>("/notifications/unread-count", { signal });

export const markNotificationRead = (id: string) =>
  apiJson<Notification>(`/notifications/${enc(id)}/read`, { method: "PATCH" });

export const markAllNotificationsRead = () =>
  apiJson<{ count: number }>("/notifications/read-all", { method: "POST" });

export const getNotificationPreferences = (signal?: AbortSignal) =>
  apiJson<NotificationPreferences>("/notification-preferences", { signal });

export const updateNotificationPreferences = (input: Partial<Record<PreferenceName, boolean>>) =>
  apiJson<NotificationPreferences>("/notification-preferences", { method: "PATCH", json: input });

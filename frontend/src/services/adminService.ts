// Admin API client. Every shape below was checked against the Java DTOs on the backend branch
// (admin.dto.*, shared.contract.UserAccountView / ContentReportView, course.dto.*Category*),
// not against docs/api, which is out of date.
import { apiJson } from "./api";
import { toQuery, type Page, type PageParams } from "./pagination";

// ---- Dashboard (GET /admin/dashboard) -------------------------------------------------------

export interface DashboardFigures {
  totalEnrolments: number;
  newEnrolmentsLast30Days: number;
  completionsLast30Days: number;
  activeLearnersLast7Days: number;
  /** Fraction from 0 to 1 (BR-ADM-03), not a percentage. */
  averageCompletionRate: number;
}

export interface DashboardCourse {
  courseId: string;
  title: string;
  /** Course status from the Course module: DRAFT, PUBLISHED or HIDDEN. */
  status: string;
  enrolments: number;
  active: number;
  completed: number;
  dropped: number;
  /** Fraction from 0 to 1. */
  completionRate: number;
  averageProgressPercent: number;
}

export interface Dashboard {
  generatedAt: string;
  figures: DashboardFigures;
  courses: DashboardCourse[];
}

export const getDashboard = (signal?: AbortSignal): Promise<Dashboard> =>
  apiJson<Dashboard>("/admin/dashboard", { signal });

// ---- Users ----------------------------------------------------------------------------------

export type AccountStatus = "ACTIVE" | "LOCKED";

// Mirrors shared.contract.UserAccountView. platformRole is a plain string on the wire.
export interface AdminUser {
  id: string;
  username: string;
  email: string;
  displayName: string;
  platformRole: string;
  status: AccountStatus;
  createdAt: string;
}

export interface UserSearchParams extends PageParams {
  q?: string;
  status?: AccountStatus | "";
}

export const searchUsers = (
  params: UserSearchParams,
  signal?: AbortSignal,
): Promise<Page<AdminUser>> =>
  apiJson<Page<AdminUser>>(`/admin/users${toQuery({ ...params })}`, { signal });

/** `reason` is optional on the server (max 500 characters) and is stored in the audit log. */
export const changeUserStatus = (
  userId: string,
  status: AccountStatus,
  reason?: string,
): Promise<AdminUser> =>
  apiJson<AdminUser>(`/admin/users/${encodeURIComponent(userId)}/status`, {
    method: "PATCH",
    json: { status, reason: reason?.trim() || null },
  });

// ---- Courses --------------------------------------------------------------------------------

export type CourseStatus = "DRAFT" | "PUBLISHED" | "HIDDEN";

// Mirrors admin.dto.AdminCourseResponse; `status` carries the course visibility.
export interface AdminCourse {
  id: string;
  title: string;
  status: CourseStatus;
  ownerId: string;
  ownerName: string | null;
  thumbnailUrl: string | null;
  /** True when an administrator hid it: only those can be restored here. */
  hiddenByAdmin: boolean;
}

export interface CourseSearchParams extends PageParams {
  q?: string;
  status?: CourseStatus | "";
}

export const searchCourses = (
  params: CourseSearchParams,
  signal?: AbortSignal,
): Promise<Page<AdminCourse>> =>
  apiJson<Page<AdminCourse>>(`/admin/courses${toQuery({ ...params })}`, {
    signal,
  });

/** Only HIDDEN and PUBLISHED are valid targets (ChangeCourseVisibilityRequest.Visibility). */
export const changeCourseVisibility = (
  courseId: string,
  visibility: "HIDDEN" | "PUBLISHED",
  reason?: string,
): Promise<AdminCourse> =>
  apiJson<AdminCourse>(
    `/admin/courses/${encodeURIComponent(courseId)}/visibility`,
    {
      method: "PATCH",
      json: { visibility, reason: reason?.trim() || null },
    },
  );

// ---- Reports --------------------------------------------------------------------------------

export type ReportStatus = "OPEN" | "RESOLVED" | "DISMISSED";
export type ReportDecision = "REMOVE_CONTENT" | "DISMISS";

// Mirrors shared.contract.ContentReportView. The view has ids only (no author or reporter names).
export interface ContentReport {
  id: string;
  commentId: string;
  commentExcerpt: string | null;
  commentAuthorId: string | null;
  courseId: string | null;
  lessonId: string | null;
  reporterId: string | null;
  reason: string | null;
  status: ReportStatus;
  createdAt: string;
  resolvedAt: string | null;
}

export interface ReportListParams extends PageParams {
  /** The server defaults to OPEN when omitted. */
  status?: ReportStatus;
}

export const listReports = (
  params: ReportListParams,
  signal?: AbortSignal,
): Promise<Page<ContentReport>> =>
  apiJson<Page<ContentReport>>(`/admin/reports${toQuery({ ...params })}`, {
    signal,
  });

export const getReport = (
  reportId: string,
  signal?: AbortSignal,
): Promise<ContentReport> =>
  apiJson<ContentReport>(`/admin/reports/${encodeURIComponent(reportId)}`, {
    signal,
  });

/** REMOVE_CONTENT removes the reported comment (report becomes RESOLVED); DISMISS keeps it. */
export const resolveReport = (
  reportId: string,
  decision: ReportDecision,
  note?: string,
): Promise<ContentReport> =>
  apiJson<ContentReport>(
    `/admin/reports/${encodeURIComponent(reportId)}/resolution`,
    {
      method: "POST",
      json: { decision, note: note?.trim() || null },
    },
  );

// ---- Audit log ------------------------------------------------------------------------------

// The values of AuditLogService.ACTIONS. Anything else is a 400 VALIDATION_ERROR.
export const AUDIT_ACTIONS = [
  "ACCOUNT_LOCKED",
  "ACCOUNT_UNLOCKED",
  "COURSE_HIDDEN",
  "COURSE_RESTORED",
  "REPORT_RESOLVED",
  "REPORT_DISMISSED",
  "CATEGORY_CREATED",
  "CATEGORY_VISIBILITY_CHANGED",
] as const;

export interface AuditEntry {
  id: string;
  occurredAt: string;
  actorId: string | null;
  action: string;
  targetType: string;
  targetId: string;
  reason: string | null;
  details: Record<string, string> | null;
}

// The controller accepts only `action` and `targetId` (AuditFilter); there is no date or
// target-type filter, so the UI must not offer one.
export interface AuditSearchParams extends PageParams {
  action?: string;
  targetId?: string;
}

export const searchAuditLog = (
  params: AuditSearchParams,
  signal?: AbortSignal,
): Promise<Page<AuditEntry>> =>
  apiJson<Page<AuditEntry>>(`/admin/audit-log${toQuery({ ...params })}`, {
    signal,
  });

// ---- Categories -----------------------------------------------------------------------------

export type CategoryStatus = "PUBLIC" | "PRIVATE";

// Mirrors course.dto.response.CategoryResponse. The field is `status`, while the PATCH body and
// the list filter call the same thing `visibility`.
export interface AdminCategory {
  id: string;
  title: string;
  description: string | null;
  status: CategoryStatus;
  slug: string;
  createdAt: string;
  createdBy: string | null;
}

export interface CategoryListParams extends PageParams {
  visibility?: CategoryStatus | "";
}

export const listCategories = (
  params: CategoryListParams,
  signal?: AbortSignal,
): Promise<Page<AdminCategory>> =>
  apiJson<Page<AdminCategory>>(`/admin/categories${toQuery({ ...params })}`, {
    signal,
  });

export interface CreateCategoryInput {
  title: string;
  /** The server accepts null (max 10000 characters). */
  description: string | null;
  status: CategoryStatus;
}

// The path is odd (`/categories/add`) but it is the real create endpoint.
export const createCategory = (
  input: CreateCategoryInput,
): Promise<AdminCategory> =>
  apiJson<AdminCategory>("/categories/add", { method: "POST", json: input });

export const changeCategoryVisibility = (
  categoryId: string,
  visibility: CategoryStatus,
): Promise<AdminCategory> =>
  apiJson<AdminCategory>(
    `/categories/${encodeURIComponent(categoryId)}/visibility`,
    { method: "PATCH", json: { visibility } },
  );

// Instructor (course authoring) API. Field names were checked against the Java DTOs of
// InstructorCourseController, InstructorContentController, CourseTeamController and
// CourseLearnersController (docs/api is outdated, so the code is the source of truth).

import { apiJson } from "./api";
import { toQuery, type Page, type PageParams } from "./pagination";

export type CourseStatus = "DRAFT" | "PUBLISHED" | "HIDDEN";
export type CourseLevel = "BEGINNER" | "INTERMEDIATE" | "ADVANCED";
export type ContentType = "VIDEO" | "TEXT" | "DOCUMENT" | "SLIDES";
export type EnrolmentStatus = "ACTIVE" | "COMPLETED" | "DROPPED";

export const COURSE_LEVELS: CourseLevel[] = ["BEGINNER", "INTERMEDIATE", "ADVANCED"];
export const CONTENT_TYPES: ContentType[] = ["VIDEO", "TEXT", "DOCUMENT", "SLIDES"];
export const ENROLMENT_STATUSES: EnrolmentStatus[] = ["ACTIVE", "COMPLETED", "DROPPED"];

/** Row of GET /instructor/courses. */
export interface InstructorCourseItem {
  id: string;
  title: string;
  slug: string;
  thumbnailUrl: string | null;
  level: CourseLevel;
  status: CourseStatus;
  categoryName: string | null;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
}

/** Editor view of one course. `version` must be sent back as `expectedVersion` on every write. */
export interface Course {
  id: string;
  title: string;
  subtitle: string | null;
  slug: string;
  description: string | null;
  requirements: string | null;
  thumbnailUrl: string | null;
  level: CourseLevel;
  status: CourseStatus;
  categoryId: string;
  categoryTitle: string | null;
  instructorId: string;
  createdAt: string;
  updatedAt: string;
  publishedAt: string | null;
  version: number;
  hiddenByAdmin: boolean;
}

/** GET /categories returns only PUBLIC categories, as a plain array (not paged). */
export interface Category {
  id: string;
  title: string;
  description: string | null;
}

export interface CreateCourseInput {
  title: string;
  subtitle?: string;
  description?: string;
  level: CourseLevel;
  requirements?: string;
  thumbnailUrl?: string;
  categoryId: string;
}

/**
 * PATCH body. On the server a missing field keeps the stored value and an empty string clears a
 * nullable text field, so the form can always send every field it shows.
 */
export interface UpdateCourseInput {
  title?: string;
  subtitle?: string;
  description?: string;
  level?: CourseLevel;
  requirements?: string;
  thumbnailUrl?: string;
  categoryId?: string;
  expectedVersion: number;
}

export interface Lesson {
  id: string;
  title: string;
  description: string | null;
  contentType: ContentType;
  contentUrl: string | null;
  content: string | null;
  durationSeconds: number | null;
  position: number;
}

export interface Section {
  id: string;
  title: string;
  description: string | null;
  position: number;
  lessons: Lesson[];
}

export interface CreateLessonInput {
  title: string;
  description?: string;
  contentType: ContentType;
  contentUrl?: string;
  content?: string;
  durationSeconds?: number;
}

/** contentType is intentionally absent: it cannot change after the lesson is created. */
export interface UpdateLessonInput {
  title?: string;
  description?: string;
  contentUrl?: string;
  content?: string;
  durationSeconds?: number;
}

export interface TeamMember {
  userId: string;
  canGrade: boolean;
  addedBy: string;
  addedAt: string;
  /** Null, like `username`, when the account was deleted. */
  displayName: string | null;
  username: string | null;
}

export interface CourseTeam {
  courseId: string;
  ownerId: string;
  members: TeamMember[];
}

export interface Learner {
  userId: string;
  learnerName: string | null;
  status: EnrolmentStatus;
  progressPercent: number;
  completedLessons: number;
  totalLessons: number;
  enrolledAt: string;
  lastAccessedAt: string | null;
  completedAt: string | null;
}

const BASE = "/instructor/courses";
const enc = encodeURIComponent;

// --- Courses ---------------------------------------------------------------------------------

export const listMyCourses = (
  params: PageParams & { status?: CourseStatus; q?: string },
  signal?: AbortSignal,
) =>
  apiJson<Page<InstructorCourseItem>>(`${BASE}${toQuery({ ...params })}`, { signal });

export const listCategories = (signal?: AbortSignal) =>
  apiJson<Category[]>("/categories", { signal });

export const createCourse = (input: CreateCourseInput) =>
  apiJson<Course>(BASE, { method: "POST", json: input });

export const getCourse = (courseId: string, signal?: AbortSignal) =>
  apiJson<Course>(`${BASE}/${enc(courseId)}`, { signal });

export const updateCourse = (courseId: string, input: UpdateCourseInput) =>
  apiJson<Course>(`${BASE}/${enc(courseId)}`, { method: "PATCH", json: input });

/** Only PUBLISHED and HIDDEN are accepted by the server. */
export const changeVisibility = (
  courseId: string,
  visibility: "PUBLISHED" | "HIDDEN",
  expectedVersion: number,
) =>
  apiJson<Course>(`${BASE}/${enc(courseId)}/visibility`, {
    method: "PATCH",
    json: { visibility, expectedVersion },
  });

// --- Content (chapters and lessons; writes only while the course is a DRAFT) ------------------

const sectionsUrl = (courseId: string) => `${BASE}/${enc(courseId)}/sections`;

export const listSections = (courseId: string, signal?: AbortSignal) =>
  apiJson<Section[]>(sectionsUrl(courseId), { signal });

export const createSection = (
  courseId: string,
  input: { title: string; description?: string },
) => apiJson<Section>(sectionsUrl(courseId), { method: "POST", json: input });

export const updateSection = (
  courseId: string,
  sectionId: string,
  input: { title?: string; description?: string },
) =>
  apiJson<Section>(`${sectionsUrl(courseId)}/${enc(sectionId)}`, {
    method: "PATCH",
    json: input,
  });

export const deleteSection = (courseId: string, sectionId: string) =>
  apiJson<void>(`${sectionsUrl(courseId)}/${enc(sectionId)}`, { method: "DELETE" });

/** `ids` must contain every section id of the course exactly once, in the new order. */
export const reorderSections = (courseId: string, ids: string[]) =>
  apiJson<Section[]>(`${sectionsUrl(courseId)}/order`, { method: "PUT", json: { ids } });

export const createLesson = (
  courseId: string,
  sectionId: string,
  input: CreateLessonInput,
) =>
  apiJson<Lesson>(`${sectionsUrl(courseId)}/${enc(sectionId)}/lessons`, {
    method: "POST",
    json: input,
  });

export const updateLesson = (
  courseId: string,
  sectionId: string,
  lessonId: string,
  input: UpdateLessonInput,
) =>
  apiJson<Lesson>(
    `${sectionsUrl(courseId)}/${enc(sectionId)}/lessons/${enc(lessonId)}`,
    { method: "PATCH", json: input },
  );

export const deleteLesson = (courseId: string, sectionId: string, lessonId: string) =>
  apiJson<void>(
    `${sectionsUrl(courseId)}/${enc(sectionId)}/lessons/${enc(lessonId)}`,
    { method: "DELETE" },
  );

/** `ids` must contain every lesson id of the section exactly once, in the new order. */
export const reorderLessons = (courseId: string, sectionId: string, ids: string[]) =>
  apiJson<Lesson[]>(`${sectionsUrl(courseId)}/${enc(sectionId)}/lessons/order`, {
    method: "PUT",
    json: { ids },
  });

// --- Team (owner only) -----------------------------------------------------------------------

const teamUrl = (courseId: string) => `${BASE}/${enc(courseId)}/team`;

export const getTeam = (courseId: string, signal?: AbortSignal) =>
  apiJson<CourseTeam>(teamUrl(courseId), { signal });

/** The server takes exactly one way of naming the account. */
export type TeamAccount = { email: string } | { username: string };

export const addTeamMember = (courseId: string, account: TeamAccount, canGrade: boolean) =>
  apiJson<TeamMember>(teamUrl(courseId), { method: "POST", json: { ...account, canGrade } });

export const updateTeamMember = (courseId: string, userId: string, canGrade: boolean) =>
  apiJson<TeamMember>(`${teamUrl(courseId)}/${enc(userId)}`, {
    method: "PATCH",
    json: { canGrade },
  });

export const removeTeamMember = (courseId: string, userId: string) =>
  apiJson<void>(`${teamUrl(courseId)}/${enc(userId)}`, { method: "DELETE" });

// --- Learners (owner or teaching assistant) --------------------------------------------------

export const listLearners = (
  courseId: string,
  params: PageParams & { status?: EnrolmentStatus },
  signal?: AbortSignal,
) =>
  apiJson<Page<Learner>>(
    `/learning/courses/${enc(courseId)}/learners${toQuery({ ...params })}`,
    { signal },
  );

// --- Courses the caller assists (teaching assistant) ------------------------------------------

export interface AssistedCourse {
  courseId: string;
  title: string;
  slug: string;
  thumbnailUrl: string | null;
  status: CourseStatus;
  categoryName: string | null;
  /** Null when the owner's account was deleted. */
  ownerName: string | null;
  canGrade: boolean;
  addedAt: string;
}

export const listAssistedCourses = (params: PageParams, signal?: AbortSignal) =>
  apiJson<Page<AssistedCourse>>(`/instructor/assisted-courses${toQuery({ ...params })}`, { signal });

/** There is no read of one membership, so the list is paged through; null when the caller does not assist it. */
export const findAssistedCourse = async (courseId: string, signal?: AbortSignal): Promise<AssistedCourse | null> => {
  for (let page = 0; ; page++) {
    const result = await listAssistedCourses({ page, size: 50 }, signal);
    const found = result.content.find((course) => course.courseId === courseId);
    if (found) return found;
    if (page + 1 >= result.page.totalPages) return null;
  }
};

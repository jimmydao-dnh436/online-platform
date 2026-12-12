// Public catalogue API (course module). Field names mirror the Java records
// course.dto.response.CourseSummary / CourseDetail / CategoryResponse; the controllers
// CatalogController and CategoryController are the source of truth.
import { apiJson } from "./api";
import { toQuery, type Page, type PageParams } from "./pagination";

export type CourseLevel = "BEGINNER" | "INTERMEDIATE" | "ADVANCED";
export type ContentType = "VIDEO" | "TEXT" | "DOCUMENT" | "SLIDES";

// Backend enum CourseSort: NEWEST = publishedAt DESC, LATEST = publishedAt ASC (the name is
// misleading on the server, so the UI labels LATEST as "Oldest first").
export type CourseSort = "NEWEST" | "LATEST";

export interface CourseSummary {
  id: string;
  slug: string;
  title: string;
  thumbnailUrl: string | null;
  categoryName: string | null;
  level: CourseLevel | null;
}

export interface PublicLesson {
  id: string;
  title: string;
  description: string | null;
  contentType: ContentType;
  durationSeconds: number | null;
  position: number;
}

export interface PublicSection {
  id: string;
  title: string;
  description: string | null;
  position: number;
  lessons: PublicLesson[];
}

export interface CourseDetail {
  id: string;
  slug: string;
  title: string;
  subTitle: string | null;
  thumbnailUrl: string | null;
  description: string | null;
  requirements: string | null;
  categorySlug: string | null;
  categoryName: string | null;
  level: CourseLevel | null;
  status: string;
  // The API exposes only the owner id, not a display name, so the UI cannot show the instructor.
  instructorId: string;
  publishedAt: string | null;
  updatedAt: string | null;
  sections: PublicSection[];
}

export interface Category {
  id: string;
  title: string;
  description: string | null;
  slug: string;
}

export interface CourseQuery extends PageParams {
  /** Backend parameter name is `keyword`; the page URL uses `search` (Navbar contract). */
  keyword?: string;
  categoryId?: string;
  level?: CourseLevel;
  sort?: CourseSort;
}

export const listCourses = (query: CourseQuery, signal?: AbortSignal) =>
  apiJson<Page<CourseSummary>>(`/courses${toQuery({ ...query })}`, { signal });

export const getCourse = (slug: string, signal?: AbortSignal) =>
  apiJson<CourseDetail>(`/courses/${encodeURIComponent(slug)}`, { signal });

export const listCategories = (signal?: AbortSignal) =>
  apiJson<Category[]>("/categories", { signal });

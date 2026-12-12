// Learning API (enrolment + study). Field names mirror learning.dto.response.* and the controllers
// EnrolmentController and StudyController; docs/api is outdated and was not used.
import { apiJson, errorMessage, isCode } from "./api";
import { ApiError } from "./errors";
import { toQuery, type Page, type PageParams } from "./pagination";

export type EnrolmentStatus = "ACTIVE" | "COMPLETED" | "DROPPED";
export type LessonState = "COMPLETED" | "IN_PROGRESS" | "NOT_STARTED" | "LOCKED";

export interface Enrolment {
  id: string;
  courseId: string;
  status: EnrolmentStatus;
  progressPercent: number;
  completedLessons: number;
  totalLessons: number;
  enrolledAt: string;
  completedAt: string | null;
  lastLessonId: string | null;
  lastAccessedAt: string | null;
}

export interface MyCourseItem {
  enrolmentId: string;
  courseId: string;
  /** Null when the course has no readable title; show a placeholder instead of an empty heading. */
  courseTitle: string | null;
  thumbnailUrl: string | null;
  ownerName: string | null;
  status: EnrolmentStatus;
  progressPercent: number;
  lastLessonId: string | null;
  lastLessonTitle: string | null;
  lastAccessedAt: string | null;
}

export interface Progress {
  courseId: string;
  percent: number;
  completedLessons: number;
  totalLessons: number;
  status: EnrolmentStatus;
}

export interface LessonOutline {
  lessonId: string;
  title: string;
  // Plain string on the wire (VIDEO, DOCUMENT, SLIDES, TEXT).
  type: string;
  position: number;
  durationSeconds: number | null;
  state: LessonState;
}

export interface ChapterOutline {
  chapterId: string;
  title: string;
  position: number;
  completedLessons: number;
  totalLessons: number;
  lessons: LessonOutline[];
}

export interface CourseOutline {
  courseId: string;
  courseTitle: string;
  progress: Progress;
  chapters: ChapterOutline[];
}

export interface LessonView {
  courseId: string;
  lessonId: string;
  title: string;
  type: string;
  durationSeconds: number | null;
  state: LessonState;
  positionSeconds: number | null;
  positionPercent: number | null;
  previousLessonId: string | null;
  nextLessonId: string | null;
  // NOT sent by the backend today: LessonViewResponse carries metadata only ("the materials come
  // from the Course module" and no learner endpoint serves them). Declared optional so the player
  // starts rendering material as soon as the API adds these fields, without another UI change.
  contentUrl?: string | null;
  content?: string | null;
}

export interface Resume {
  courseId: string;
  lessonId: string;
  positionSeconds: number | null;
  positionPercent: number | null;
  reason: "LAST_LESSON" | "NOT_STARTED" | "LAST_LESSON_REMOVED" | "COURSE_COMPLETED";
}

export interface LessonProgress {
  lessonId: string;
  state: LessonState;
  positionSeconds: number | null;
  positionPercent: number | null;
  completedAt: string | null;
  /** False when the server ignored the write because a newer position was already stored. */
  applied: boolean;
  courseProgress: Progress;
}

export interface CompleteLessonResult {
  lessonId: string;
  completedAt: string;
  courseProgress: Progress;
  nextLessonId: string | null;
}

export interface MyCoursesQuery extends PageParams {
  /** Backend default is ACTIVE; DROPPED is rejected with VALIDATION_ERROR. */
  status?: Exclude<EnrolmentStatus, "DROPPED">;
}

const base = (courseId: string) =>
  `/learning/courses/${encodeURIComponent(courseId)}`;

/**
 * My enrolment in a course, or null when I am not enrolled. The backend answers 404
 * ENROLMENT_NOT_FOUND for "not enrolled", which is a normal state here and not an error.
 */
export const getEnrolment = async (
  courseId: string,
  signal?: AbortSignal,
): Promise<Enrolment | null> => {
  try {
    return await apiJson<Enrolment>(`${base(courseId)}/enrolment`, { signal });
  } catch (err) {
    if (isCode(err, "ENROLMENT_NOT_FOUND") || isCode(err, "NOT_ENROLLED")) {
      return null;
    }
    throw err;
  }
};

export const enrol = (courseId: string) =>
  apiJson<Enrolment>(`${base(courseId)}/enrolment`, { method: "POST" });

export const leaveCourse = (courseId: string) =>
  apiJson<void>(`${base(courseId)}/enrolment`, { method: "DELETE" });

export const listMyCourses = (query: MyCoursesQuery, signal?: AbortSignal) =>
  apiJson<Page<MyCourseItem>>(`/learning/my-courses${toQuery({ ...query })}`, {
    signal,
  });

export const getOutline = (courseId: string, signal?: AbortSignal) =>
  apiJson<CourseOutline>(`${base(courseId)}/outline`, { signal });

export const getResume = (courseId: string, signal?: AbortSignal) =>
  apiJson<Resume>(`${base(courseId)}/resume`, { signal });

export const openLesson = (
  courseId: string,
  lessonId: string,
  signal?: AbortSignal,
) =>
  apiJson<LessonView>(`${base(courseId)}/lessons/${encodeURIComponent(lessonId)}`, {
    signal,
  });

/**
 * Stores where the learner stopped. `keepalive` lets the request outlive a closing page
 * (pagehide); the body is tiny, well under the 64 KiB limit that flag imposes.
 */
export const savePosition = (
  courseId: string,
  lessonId: string,
  position: { positionSeconds?: number; positionPercent?: number },
  keepalive = false,
) =>
  apiJson<LessonProgress>(
    `${base(courseId)}/lessons/${encodeURIComponent(lessonId)}/position`,
    {
      method: "PUT",
      keepalive,
      json: { ...position, recordedAt: new Date().toISOString() },
    },
  );

/** Idempotent on the server: completing a finished lesson again returns the same result. */
export const completeLesson = (courseId: string, lessonId: string) =>
  apiJson<CompleteLessonResult>(
    `${base(courseId)}/lessons/${encodeURIComponent(lessonId)}/complete`,
    { method: "POST" },
  );

// The server `detail` for these codes embeds ids ("Course <uuid> does not exist") or is phrased for
// developers, so the UI uses fixed sentences. Codes come from learning.exception.LearningErrors.
const LEARNING_MESSAGES: Record<string, string> = {
  COURSE_NOT_FOUND: "This course does not exist or is no longer available.",
  COURSE_NOT_PUBLISHED: "This course is not published, so it cannot be joined.",
  ALREADY_ENROLLED: "You are already enrolled in this course.",
  ENROLMENT_FORBIDDEN:
    "Your account cannot enrol in this course (administrators and the course team cannot).",
  ENROLMENT_NOT_FOUND: "You are not enrolled in this course.",
  ENROLMENT_COMPLETED: "A completed course cannot be left.",
  LESSON_NOT_FOUND: "This lesson is not part of the course.",
  LESSON_LOCKED: "This lesson is locked. Complete the previous lessons first.",
  COMPLETION_THRESHOLD_NOT_MET:
    "Keep watching or reading a little more before marking this lesson complete.",
};

/** Like errorMessage, with fixed sentences for the learning-specific error codes. */
export const learningErrorMessage = (err: unknown): string =>
  err instanceof ApiError && err.code && LEARNING_MESSAGES[err.code]
    ? LEARNING_MESSAGES[err.code]
    : errorMessage(err);

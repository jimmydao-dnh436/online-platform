import { useAsync } from "../../hooks/useAsync";
import { findAssistedCourse, getCourse, listSections } from "../../services/instructorService";
import { getEnrolment, getOutline } from "../../services/learningService";

interface CourseHeading {
  courseTitle: string;
  lessonTitle?: string;
}

/**
 * Titles for pages reached from a notification, whose path only carries ids. Learners read them from the course
 * outline; the course team cannot study the course, so it reads them from the teaching side.
 */
const loadHeading = async (courseId: string, lessonId: string | undefined, signal: AbortSignal): Promise<CourseHeading> => {
  const enrolment = await getEnrolment(courseId, signal);
  if (enrolment && enrolment.status !== "DROPPED") {
    const outline = await getOutline(courseId, signal);
    const lesson = outline.chapters.flatMap((chapter) => chapter.lessons).find((item) => item.lessonId === lessonId);
    return { courseTitle: outline.courseTitle, lessonTitle: lesson?.title };
  }
  const courseTitle = (await findAssistedCourse(courseId, signal))?.title ?? (await getCourse(courseId, signal)).title;
  if (!lessonId) return { courseTitle };
  const sections = await listSections(courseId, signal);
  return { courseTitle, lessonTitle: sections.flatMap((section) => section.lessons).find((item) => item.id === lessonId)?.title };
};

/** The titles are extra context: while they load, or when they cannot be read, the page simply omits them. */
export const useCourseHeading = (courseId: string, lessonId?: string) =>
  useAsync((signal) => loadHeading(courseId, lessonId, signal), [courseId, lessonId]).data;

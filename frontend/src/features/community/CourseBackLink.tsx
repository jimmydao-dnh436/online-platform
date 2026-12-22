import { Link } from "react-router-dom";
import { useAsync } from "../../hooks/useAsync";
import { getEnrolment } from "../../services/learningService";

/** Learners go back to the player; the course team cannot study it and goes to the instructor screen. */
const CourseBackLink = ({ courseId, lessonId }: { courseId: string; lessonId?: string }) => {
  const enrolment = useAsync((signal) => getEnrolment(courseId, signal), [courseId]);
  if (enrolment.loading) return null;
  // Unknown (offline, server fault) is treated as a learner: the player also works offline.
  const studying = enrolment.data !== null;
  const to = studying ? `/learn/${courseId}${lessonId ? `?lesson=${lessonId}` : ""}` : `/instructor/courses/${courseId}`;
  return (
    <Link to={to} className="text-sm text-blue-700 underline">
      {!studying ? "Go to the instructor view" : lessonId ? "Open the lesson" : "Back to the course"}
    </Link>
  );
};

export default CourseBackLink;

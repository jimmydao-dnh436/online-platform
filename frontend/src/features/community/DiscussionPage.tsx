import { Link, useParams } from "react-router-dom";
import CourseBackLink from "./CourseBackLink";
import LessonDiscussion from "./LessonDiscussion";
import { useCourseHeading } from "./useCourseHeading";

// Same path as the link the backend puts in a reply notification. It also serves the course team,
// who cannot open the learner's player.
const DiscussionPage = () => {
  const { courseId = "", lessonId = "" } = useParams();
  const heading = useCourseHeading(courseId, lessonId);
  return (
    <div className="mx-auto w-full max-w-3xl px-4 sm:px-6">
      {heading && <p className="break-words text-sm font-semibold text-blue-800">{heading.courseTitle}</p>}
      <h1 className="mt-1 text-3xl font-bold text-gray-900">Lesson discussion</h1>
      {heading?.lessonTitle && <p className="mt-1 break-words text-lg text-gray-800">{heading.lessonTitle}</p>}
      <p className="mt-2 flex flex-wrap gap-4 text-sm">
        <CourseBackLink courseId={courseId} lessonId={lessonId} />
        <Link to={`/courses/${courseId}/announcements`} className="text-blue-700 underline">Course announcements</Link>
      </p>
      <div className="mt-6">
        <LessonDiscussion key={lessonId} courseId={courseId} lessonId={lessonId} />
      </div>
    </div>
  );
};

export default DiscussionPage;

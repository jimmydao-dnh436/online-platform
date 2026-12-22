import { Link } from "react-router-dom";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import type { CourseOutline } from "../../services/learningService";

// Shown in place of "My learning" when the server cannot be reached: what this device can open.
const SavedCourses = ({ courses, onRetry }: { courses: CourseOutline[]; onRetry: () => void }) => (
  <div className="flex flex-col items-start gap-4">
    {courses.length === 0 ? (
      <EmptyState
        title="No courses are saved on this device"
        description="While connected, open a course and choose “Save reading lessons offline”."
      />
    ) : (
      <>
        <p className="text-sm text-gray-800">Showing the courses saved on this device while the server cannot be reached.</p>
        <ul className="flex w-full flex-col gap-3">
          {courses.map((course) => (
            <li key={course.courseId} className="rounded-xl border border-gray-200 bg-white p-4">
              <Link to={`/learn/${course.courseId}`} className="font-semibold text-blue-800 underline break-words">
                {course.courseTitle}
              </Link>
            </li>
          ))}
        </ul>
      </>
    )}
    <Button variant="secondary" size="sm" onClick={onRetry}>Try again</Button>
  </div>
);

export default SavedCourses;

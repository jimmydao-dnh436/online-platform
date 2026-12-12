import { Link } from "react-router-dom";
import type { CourseSummary } from "../../services/courseService";
import { LEVEL_LABELS } from "./format";
import Thumbnail from "./Thumbnail";

const CourseCard = ({ course }: { course: CourseSummary }) => (
  <li className="flex flex-col overflow-hidden rounded-xl border border-gray-200 bg-white shadow-sm focus-within:ring-2 focus-within:ring-blue-600">
    <Thumbnail url={course.thumbnailUrl} alt="" className="aspect-video w-full" />
    <div className="flex flex-1 flex-col gap-2 p-4">
      <h2 className="text-lg font-semibold text-gray-900 break-words">
        {/* The whole title is the link target; the card has one tab stop. */}
        <Link
          to={`/courses/${encodeURIComponent(course.slug)}`}
          className="hover:underline focus:outline-none"
        >
          {course.title}
        </Link>
      </h2>
      <p className="mt-auto flex flex-wrap gap-2 text-sm text-gray-700">
        {course.categoryName && (
          <span className="rounded-full bg-gray-100 px-2 py-0.5">{course.categoryName}</span>
        )}
        {course.level && (
          <span className="rounded-full bg-blue-50 px-2 py-0.5 text-blue-800">
            {LEVEL_LABELS[course.level]}
          </span>
        )}
      </p>
    </div>
  </li>
);

export default CourseCard;

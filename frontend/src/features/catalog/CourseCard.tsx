import { BarChart3 } from "lucide-react";
import { Link } from "react-router-dom";
import type { CourseSummary } from "../../services/courseService";
import { LEVEL_LABELS } from "./format";
import Thumbnail from "./Thumbnail";

// Layout idea: picture on top, small category label, bold title, then a level badge at the bottom.
// Only fields the API really returns are shown (no rating or provider, which the backend does not have).
const CourseCard = ({ course }: { course: CourseSummary }) => (
  <li className="group relative flex flex-col overflow-hidden rounded-2xl border border-gray-200 bg-white shadow-sm transition hover:-translate-y-0.5 hover:shadow-md focus-within:ring-2 focus-within:ring-blue-600">
    <Thumbnail url={course.thumbnailUrl} alt="" seed={course.title} className="aspect-video w-full" />
    <div className="flex flex-1 flex-col gap-2 p-4">
      {course.categoryName && (
        <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">{course.categoryName}</p>
      )}
      <h2 className="text-lg font-semibold leading-snug text-gray-900 break-words">
        {/* The whole card is clickable through this link (after:absolute covers the card); one tab stop per card. */}
        <Link
          to={`/courses/${encodeURIComponent(course.slug)}`}
          className="after:absolute after:inset-0 after:content-[''] hover:underline focus:outline-none"
        >
          {course.title}
        </Link>
      </h2>
      {course.level && (
        <p className="mt-auto flex items-center gap-1.5 pt-2 text-sm text-gray-700">
          <BarChart3 size={16} aria-hidden="true" className="text-gray-500" />
          <span>{LEVEL_LABELS[course.level]}</span>
        </p>
      )}
    </div>
  </li>
);

export default CourseCard;

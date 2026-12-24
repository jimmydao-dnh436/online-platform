import { CheckCircle2, ChevronDown } from "lucide-react";
import { useId, useState } from "react";
import { Link } from "react-router-dom";
import { useReveal } from "../../hooks/useReveal";
import { formatDate } from "../../lib/format";
import type { MyCourseItem } from "../../services/learningService";
import Thumbnail from "../catalog/Thumbnail";
import CourseOutlinePreview from "./CourseOutlinePreview";
import ProgressBar from "./ProgressBar";

const SUB_LINK = "rounded text-sm font-semibold text-blue-800 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600";

// One enrolled course as a horizontal row: what it is, how far the learner got and the next step.
const EnrolledCourseCard = ({ item }: { item: MyCourseItem }) => {
  const [expanded, setExpanded] = useState(false);
  const outlineId = useId();
  const { ref: revealRef, className: revealClass } = useReveal();

  const title = item.courseTitle ?? "Untitled course";
  const completed = item.status === "COMPLETED";
  const action = completed ? "Review" : item.lastAccessedAt ? "Resume" : "Start";
  const player = `/learn/${item.courseId}`;

  return (
    <article ref={revealRef} className={`${revealClass} surface-card overflow-hidden`}>
      <div className="flex flex-col sm:flex-row">
        <Thumbnail url={item.thumbnailUrl} alt="" seed={title} className="h-28 w-full sm:h-auto sm:w-44 sm:shrink-0" />
        <div className="flex min-w-0 flex-1 flex-col gap-3 p-4 sm:p-5">
          <div>
            {item.ownerName && <p className="text-sm text-gray-700 break-words">{item.ownerName}</p>}
            <h2 className="text-lg font-bold text-gray-900 break-words">
              <Link to={player} className="rounded hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600">
                {title}
              </Link>
            </h2>
          </div>

          <div>
            {completed ? (
              <p className="flex items-center gap-1.5 text-sm font-semibold text-emerald-800">
                <CheckCircle2 size={18} aria-hidden="true" /> Completed
              </p>
            ) : (
              <ProgressBar percent={item.progressPercent} label={`Progress in ${title}`} />
            )}
            <p className="mt-1 text-sm text-gray-700">
              {[
                completed ? null : `${item.progressPercent}% complete`,
                item.lastAccessedAt ? `Last studied ${formatDate(item.lastAccessedAt)}` : "Not started yet",
              ]
                .filter(Boolean)
                .join(" · ")}
            </p>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3">
            <p className="min-w-0 text-sm text-gray-900 break-words">
              {!completed && item.lastLessonTitle && (
                <>
                  <span className="text-gray-700">Last lesson: </span>
                  {item.lastLessonTitle}
                </>
              )}
            </p>
            {/* The player asks GET .../resume itself, so one link is enough to continue. */}
            <Link
              to={player}
              aria-label={`${action} ${title}`}
              className="ml-auto inline-flex items-center justify-center rounded-lg bg-blue-700 px-5 py-2 font-medium text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
            >
              {action}
            </Link>
          </div>
        </div>
      </div>

      <div className="flex flex-wrap items-center gap-x-5 gap-y-2 border-t border-gray-200 px-4 py-3 sm:px-5">
        <button
          type="button"
          aria-expanded={expanded}
          aria-controls={outlineId}
          aria-label={`Course outline of ${title}`}
          onClick={() => setExpanded((open) => !open)}
          className={`${SUB_LINK} inline-flex items-center gap-1`}
        >
          Course outline
          <ChevronDown size={16} aria-hidden="true" className={`transition-transform ${expanded ? "rotate-180" : ""}`} />
        </button>
        <Link to={`${player}/assessments`} aria-label={`Assessments of ${title}`} className={SUB_LINK}>Assessments</Link>
        <Link to={`/courses/${item.courseId}/announcements`} aria-label={`Announcements of ${title}`} className={SUB_LINK}>Announcements</Link>
      </div>

      <div id={outlineId} hidden={!expanded} className="border-t border-gray-200 p-4 sm:px-5">
        {expanded && <CourseOutlinePreview courseId={item.courseId} lastLessonId={item.lastLessonId} />}
      </div>
    </article>
  );
};

export default EnrolledCourseCard;

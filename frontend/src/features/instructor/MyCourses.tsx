import { useState } from "react";
import { Link } from "react-router-dom";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { listMyCourses, type CourseStatus } from "../../services/instructorService";
import { safeHttpUrl } from "../../lib/safeUrl";
import { COURSE_LEVEL_LABELS, COURSE_STATUS_LABELS } from "../../lib/labels";
import { formatDate, INPUT_CLASS } from "./helpers";
import StatusBadge from "./StatusBadge";

const PAGE_SIZE = 10;
const STATUSES: CourseStatus[] = ["DRAFT", "PUBLISHED", "HIDDEN"];

const LINK_BUTTON =
  "inline-flex items-center justify-center rounded-lg bg-blue-700 px-4 py-2 font-medium text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2";

const MyCourses = () => {
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState<CourseStatus | "">("");

  const { data, error, loading, reload } = useAsync(
    (signal) =>
      listMyCourses({ page, size: PAGE_SIZE, status: status || undefined }, signal),
    [page, status],
    { keepPreviousData: true },
  );

  const newCourseLink = (
    <Link to="/instructor/courses/new" className={LINK_BUTTON}>
      Create course
    </Link>
  );

  return (
    <div className="mx-auto max-w-5xl px-4">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-bold">My courses</h1>
        <div className="flex flex-wrap items-center gap-4">
          <Link to="/instructor/assisted" className="font-semibold text-blue-800 underline">Courses you assist</Link>
          {newCourseLink}
        </div>
      </div>

      <div className="mt-4 max-w-xs">
        <label htmlFor="status-filter" className="block text-sm font-medium text-gray-800">
          Status
        </label>
        <select
          id="status-filter"
          className={INPUT_CLASS}
          value={status}
          onChange={(event) => {
            setStatus(event.target.value as CourseStatus | "");
            setPage(0);
          }}
        >
          <option value="">All</option>
          {STATUSES.map((value) => (
            <option key={value} value={value}>
              {COURSE_STATUS_LABELS[value]}
            </option>
          ))}
        </select>
      </div>

      <div className="mt-6" aria-live="polite">
        {loading && !data && <Spinner />}
        {error !== undefined && <ErrorMessage error={error} onRetry={reload} />}
        {data && data.content.length === 0 && (
          <EmptyState
            title={status ? "No courses with this status" : "You have no courses yet"}
            description={
              status ? undefined : "Create your first course and add modules and lessons to it."
            }
            action={status ? undefined : newCourseLink}
          />
        )}
      </div>

      {data && data.content.length > 0 && (
        <ul className="mt-2 space-y-3">
          {data.content.map((course) => {
            const thumbnail = safeHttpUrl(course.thumbnailUrl);
            return (
              <li
                key={course.id}
                className="flex flex-col gap-3 rounded-xl border border-gray-200 bg-white p-4 sm:flex-row sm:items-center"
              >
                {thumbnail ? (
                  <img
                    src={thumbnail}
                    alt=""
                    loading="lazy"
                    referrerPolicy="no-referrer"
                    className="h-24 w-full rounded-lg object-cover sm:h-16 sm:w-28"
                  />
                ) : (
                  <div
                    aria-hidden="true"
                    className="hidden h-16 w-28 shrink-0 rounded-lg bg-gray-100 sm:block"
                  />
                )}
                <div className="min-w-0 flex-1">
                  <h2 className="break-words text-lg font-semibold">
                    <Link
                      to={`/instructor/courses/${course.id}`}
                      className="text-blue-800 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600"
                    >
                      {course.title}
                    </Link>
                  </h2>
                  <p className="mt-1 text-sm text-gray-600">
                    {COURSE_LEVEL_LABELS[course.level]}
                    {course.categoryName ? ` - ${course.categoryName}` : ""} - Updated{" "}
                    {formatDate(course.updatedAt)}
                  </p>
                </div>
                <StatusBadge status={course.status} />
              </li>
            );
          })}
        </ul>
      )}

      {data && (
        <div className="mt-6">
          <Pagination page={data.page} onChange={setPage} />
        </div>
      )}
    </div>
  );
};

export default MyCourses;

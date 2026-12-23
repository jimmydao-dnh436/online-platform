import { useState } from "react";
import { Link } from "react-router-dom";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { listAssistedCourses } from "../../services/instructorService";
import StatusBadge from "./StatusBadge";

const AssistedCourses = () => {
  const [page, setPage] = useState(0);
  const { data, error, loading, reload } = useAsync(
    (signal) => listAssistedCourses({ page, size: 10 }, signal),
    [page],
    { keepPreviousData: true },
  );

  return (
    <div className="mx-auto max-w-5xl px-4">
      <Link to="/instructor" className="text-sm text-blue-800 hover:underline">← My courses</Link>
      <h1 className="mt-2 text-3xl font-bold">Courses you assist</h1>
      <p className="mt-2 text-gray-700">Courses where an owner added you as a teaching assistant.</p>
      <div className="mt-6" aria-live="polite">
        {loading && !data && <Spinner label="Loading courses" />}
        {error !== undefined && <ErrorMessage error={error} onRetry={reload} />}
        {data && data.content.length === 0 && (
          <EmptyState title="You do not assist any course" description="A course owner can add you with your username or email." />
        )}
      </div>
      {data && data.content.length > 0 && (
        <ul className="mt-2 space-y-3">
          {data.content.map((course) => (
            <li key={course.courseId} className="flex flex-col gap-3 rounded-xl border border-gray-200 bg-white p-4 sm:flex-row sm:items-center">
              <div className="min-w-0 flex-1">
                <h2 className="break-words text-lg font-semibold">
                  <Link to={`/instructor/assisted/${course.courseId}`} className="text-blue-800 hover:underline focus-visible:ring-2 focus-visible:ring-blue-600">{course.title}</Link>
                </h2>
                <p className="mt-1 break-words text-sm text-gray-600">
                  Owner: {course.ownerName ?? "Deleted account"}{course.categoryName ? ` · ${course.categoryName}` : ""}
                </p>
                <p className="mt-1 text-sm text-gray-700">{course.canGrade ? "You can grade submissions" : "View only, no grading"}</p>
              </div>
              <span className="self-start sm:self-auto"><StatusBadge status={course.status} /></span>
            </li>
          ))}
        </ul>
      )}
      {data && <div className="mt-6"><Pagination page={data.page} onChange={setPage} /></div>}
    </div>
  );
};

export default AssistedCourses;

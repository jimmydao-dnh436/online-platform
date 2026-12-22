import { useState } from "react";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import {
  ENROLMENT_STATUSES,
  listLearners,
  type EnrolmentStatus,
} from "../../services/instructorService";
import { plural } from "../../lib/format";
import { ENROLMENT_STATUS_LABELS } from "../../lib/labels";
import { formatDate, INPUT_CLASS, instructorErrorMessage, isForbidden } from "./helpers";

const PAGE_SIZE = 20;

// Visible to the owner and to teaching assistants (backend: NOT_COURSE_TEAM / 403 for others).
const LearnersTab = ({ courseId }: { courseId: string }) => {
  const [page, setPage] = useState(0);
  const [status, setStatus] = useState<EnrolmentStatus | "">("");

  const { data, error, loading, reload } = useAsync(
    (signal) =>
      listLearners(courseId, { page, size: PAGE_SIZE, status: status || undefined }, signal),
    [courseId, page, status],
    { keepPreviousData: true },
  );

  return (
    <div>
      <div className="max-w-xs">
        <label htmlFor="learner-status" className="block text-sm font-medium text-gray-800">
          Enrolment status
        </label>
        <select
          id="learner-status"
          className={INPUT_CLASS}
          value={status}
          onChange={(event) => {
            setStatus(event.target.value as EnrolmentStatus | "");
            setPage(0);
          }}
        >
          <option value="">All</option>
          {ENROLMENT_STATUSES.map((value) => (
            <option key={value} value={value}>
              {ENROLMENT_STATUS_LABELS[value]}
            </option>
          ))}
        </select>
      </div>

      <div className="mt-4" aria-live="polite">
        {loading && !data && <Spinner />}
        {error !== undefined &&
          (isForbidden(error) ? (
            <p role="alert" className="rounded-lg border border-amber-300 bg-amber-50 p-4 text-amber-900">
              {instructorErrorMessage(error)}
            </p>
          ) : (
            <ErrorMessage error={error} onRetry={reload} />
          ))}
        {data && data.content.length === 0 && (
          <EmptyState title="No learners found" description="Nobody matches this filter yet." />
        )}
      </div>

      {data && data.content.length > 0 && (
        <ul className="mt-2 space-y-3">
          {data.content.map((learner) => (
            <li key={learner.userId} className="rounded-xl border border-gray-200 bg-white p-4">
              <div className="flex flex-wrap items-center justify-between gap-2">
                {/* learnerName is null when the account directory has no such user. */}
                <p className="min-w-0 break-words font-semibold">
                  {learner.learnerName ?? "Unknown learner"}
                </p>
                <span className="rounded-full border border-gray-400 bg-gray-100 px-2.5 py-0.5 text-xs font-semibold">
                  {ENROLMENT_STATUS_LABELS[learner.status]}
                </span>
              </div>
              <div className="mt-2 flex items-center gap-3">
                <progress
                  className="h-2 w-full max-w-xs"
                  max={100}
                  value={learner.progressPercent}
                  aria-label={`Progress of ${learner.learnerName ?? "learner"}`}
                />
                <span className="text-sm text-gray-700">
                  {learner.progressPercent}% ({learner.completedLessons} of {plural(learner.totalLessons, "lesson")})
                </span>
              </div>
              <p className="mt-1 text-xs text-gray-600">
                Enrolled {formatDate(learner.enrolledAt)} - Last active {formatDate(learner.lastAccessedAt, "never")}
                {learner.completedAt ? ` - Completed ${formatDate(learner.completedAt)}` : ""}
              </p>
            </li>
          ))}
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

export default LearnersTab;

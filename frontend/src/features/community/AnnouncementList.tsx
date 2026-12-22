import { useState } from "react";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatDateTime } from "../../lib/format";
import { listAnnouncements } from "../../services/communityService";

interface AnnouncementListProps {
  courseId: string;
  emptyText: string;
  /** Change it to read the list again after posting. */
  version?: number;
}

/** Newest first. Read by enrolled learners and the course team. */
const AnnouncementList = ({ courseId, emptyText, version = 0 }: AnnouncementListProps) => {
  const [page, setPage] = useState(0);
  const { data, error, loading, reload } = useAsync(
    (signal) => listAnnouncements(courseId, { page, size: 10 }, signal),
    [courseId, page, version],
    { keepPreviousData: true },
  );
  return (
    <div className="space-y-4" aria-live="polite">
      {loading && !data && <Spinner label="Loading announcements" />}
      {error !== undefined && <ErrorMessage error={error} onRetry={reload} />}
      {data && data.content.length === 0 && error === undefined && <EmptyState title="No announcements yet" description={emptyText} />}
      {data && data.content.length > 0 && (
        <>
          <ul className="space-y-3">
            {data.content.map((item) => (
              <li key={item.id} className="rounded-xl border border-gray-200 bg-white p-5">
                <h3 className="break-words text-lg font-semibold text-gray-900">{item.title}</h3>
                <p className="text-sm text-gray-600">{formatDateTime(item.createdAt)}</p>
                <p className="mt-2 whitespace-pre-line break-words text-gray-800">{item.content}</p>
              </li>
            ))}
          </ul>
          <Pagination page={data.page} onChange={setPage} />
        </>
      )}
    </div>
  );
};

export default AnnouncementList;

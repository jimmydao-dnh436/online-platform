import { useState } from "react";
import EmptyState from "../../components/ui/EmptyState";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { AUDIT_ACTIONS, searchAuditLog } from "../../services/adminService";
import { AdminError, PageHeader, TableScroll } from "./AdminParts";
import { formatDateTime } from "./format";
import { usePageFor } from "./listState";
import { FIELD_CLASS, TD_CLASS, TH_CLASS } from "./styles";
import { useDebouncedValue } from "./useDebouncedValue";

const PAGE_SIZE = 20;
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const ACTION_LABELS: Record<string, string> = {
  ACCOUNT_LOCKED: "Account locked",
  ACCOUNT_UNLOCKED: "Account unlocked",
  COURSE_HIDDEN: "Course hidden",
  COURSE_RESTORED: "Course restored",
  REPORT_RESOLVED: "Report resolved",
  REPORT_DISMISSED: "Report dismissed",
  CATEGORY_CREATED: "Category created",
  CATEGORY_VISIBILITY_CHANGED: "Category visibility changed",
};

// Read-only on purpose. The endpoint filters by action and target id only: it has no date range
// or target-type filter, so none is offered here.
const AuditLog = () => {
  const [action, setAction] = useState("");
  const [targetText, setTargetText] = useState("");
  const typed = useDebouncedValue(targetText.trim());
  // A half-typed id would be a 400 from the server, so it is only sent once it is a full UUID.
  const targetId = UUID_PATTERN.test(typed) ? typed : "";
  const invalidTarget = typed !== "" && targetId === "";
  const [page, setPage] = usePageFor(`${action}|${targetId}`);

  const { data, error, loading, reload } = useAsync(
    (signal) => searchAuditLog({ action, targetId, page, size: PAGE_SIZE }, signal),
    [action, targetId, page],
    { keepPreviousData: true },
  );

  const filtering = action !== "" || targetId !== "";

  return (
    <div className="space-y-6">
      <PageHeader title="Audit log" description="Administrator actions, newest first. Times are shown in your time zone." />

      <form role="search" aria-label="Filter audit log" className="flex flex-wrap items-start gap-4" onSubmit={(e) => e.preventDefault()}>
        <div className="flex flex-col gap-1">
          <label htmlFor="audit-action" className="text-sm font-medium text-gray-800">Action</label>
          <select id="audit-action" value={action} onChange={(e) => setAction(e.target.value)} className={FIELD_CLASS}>
            <option value="">All actions</option>
            {AUDIT_ACTIONS.map((value) => (
              <option key={value} value={value}>{ACTION_LABELS[value]}</option>
            ))}
          </select>
        </div>
        <div className="flex min-w-64 flex-1 flex-col gap-1">
          <label htmlFor="audit-target" className="text-sm font-medium text-gray-800">Target id</label>
          <input
            id="audit-target"
            type="search"
            value={targetText}
            onChange={(e) => setTargetText(e.target.value)}
            placeholder="Full UUID of the user, course, report or category"
            aria-invalid={invalidTarget}
            aria-describedby={invalidTarget ? "audit-target-hint" : undefined}
            className={FIELD_CLASS}
          />
          {invalidTarget && (
            <p id="audit-target-hint" className="text-xs text-red-700">Enter a complete UUID to filter.</p>
          )}
        </div>
      </form>

      {error !== undefined ? (
        <AdminError error={error} onRetry={reload} />
      ) : !data ? (
        <Spinner label="Loading audit log" />
      ) : data.content.length === 0 ? (
        <EmptyState title={filtering ? "No entries match" : "No entries yet"} />
      ) : (
        <div className="space-y-4" aria-busy={loading}>
          <TableScroll label="Audit log entries">
            <table className="min-w-full divide-y divide-gray-200">
              <caption className="sr-only">
                Audit log, page {data.page.number + 1} of {Math.max(data.page.totalPages, 1)}
              </caption>
              <thead className="bg-gray-50">
                <tr>
                  <th scope="col" className={TH_CLASS}>Time</th>
                  <th scope="col" className={TH_CLASS}>Action</th>
                  <th scope="col" className={TH_CLASS}>Target</th>
                  <th scope="col" className={TH_CLASS}>Actor</th>
                  <th scope="col" className={TH_CLASS}>Reason</th>
                  <th scope="col" className={TH_CLASS}>Details</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {data.content.map((entry) => (
                  <tr key={entry.id}>
                    <th scope="row" className={`${TD_CLASS} whitespace-nowrap text-left font-medium`}>
                      <time dateTime={entry.occurredAt}>{formatDateTime(entry.occurredAt)}</time>
                    </th>
                    <td className={`${TD_CLASS} whitespace-nowrap`}>{ACTION_LABELS[entry.action] ?? entry.action}</td>
                    <td className={TD_CLASS}>
                      {entry.targetType}
                      <span className="block break-all text-xs text-gray-600">{entry.targetId}</span>
                    </td>
                    <td className={`${TD_CLASS} break-all text-xs`}>{entry.actorId ?? "-"}</td>
                    <td className={`${TD_CLASS} max-w-xs break-words`}>{entry.reason ?? "-"}</td>
                    <td className={TD_CLASS}>
                      {entry.details && Object.keys(entry.details).length > 0
                        ? Object.entries(entry.details).map(([key, value]) => (
                            <span key={key} className="block">{key}: {value}</span>
                          ))
                        : "-"}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
          <Pagination page={data.page} onChange={setPage} />
        </div>
      )}
    </div>
  );
};

export default AuditLog;

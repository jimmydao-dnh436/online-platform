import { useState } from "react";
import CopyableId from "../../components/ui/CopyableId";
import EmptyState from "../../components/ui/EmptyState";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { ACCOUNT_STATUS_LABELS, AUDIT_ACTION_LABELS, CATEGORY_STATUS_LABELS, COURSE_STATUS_LABELS, REPORT_STATUS_LABELS, labelFor } from "../../lib/labels";
import { AUDIT_ACTIONS, searchAuditLog } from "../../services/adminService";
import { AdminError, PageHeader, TableScroll } from "./AdminParts";
import { formatDateTime } from "./format";
import { usePageFor } from "./listState";
import { FIELD_CLASS, TD_CLASS, TH_CLASS } from "./styles";
import { useDebouncedValue } from "./useDebouncedValue";
import { useAuth } from "../../useAuth";

const PAGE_SIZE = 20;
const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const STATE_LABELS: Record<string, string> = {
  ...ACCOUNT_STATUS_LABELS,
  ...CATEGORY_STATUS_LABELS,
  ...COURSE_STATUS_LABELS,
  ...REPORT_STATUS_LABELS,
};

const TARGET_LABELS: Record<string, string> = { ACCOUNT: "Account", COURSE: "Course", CATEGORY: "Category", REPORT: "Report" };

/** The recorded key/value pairs as one sentence; ids among them are left out. */
const describeChange = (details: Record<string, string> | null): string => {
  const word = (value: string) => labelFor(STATE_LABELS, value);
  if (details?.before && details.after) return `Changed from ${word(details.before)} to ${word(details.after)}.`;
  if (details?.from && details.to) return `Changed from ${word(details.from)} to ${word(details.to)}.`;
  if (details?.title) return `“${details.title}” was created${details.status ? ` as ${word(details.status).toLowerCase()}` : ""}.`;
  if (details?.after) return `Now: ${word(details.after)}.`;
  return "No further details";
};

// Read-only on purpose. The endpoint filters by action and target id only: it has no date range
// or target-type filter, so none is offered here.
const AuditLog = () => {
  const { user: me } = useAuth();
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
              <option key={value} value={value}>{labelFor(AUDIT_ACTION_LABELS, value)}</option>
            ))}
          </select>
        </div>
        <div className="flex min-w-64 flex-1 flex-col gap-1">
          <label htmlFor="audit-target" className="text-sm font-medium text-gray-800">Record ID</label>
          <input
            id="audit-target"
            type="search"
            value={targetText}
            onChange={(e) => setTargetText(e.target.value)}
            placeholder="Paste the ID of an account, course, report or category"
            aria-invalid={invalidTarget}
            aria-describedby={invalidTarget ? "audit-target-hint" : undefined}
            className={FIELD_CLASS}
          />
          {invalidTarget && (
            <p id="audit-target-hint" className="text-xs text-red-700">Paste the complete ID (use Copy in the table).</p>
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
                  <th scope="col" className={TH_CLASS}>Record</th>
                  <th scope="col" className={TH_CLASS}>Done by</th>
                  <th scope="col" className={TH_CLASS}>Reason</th>
                  <th scope="col" className={TH_CLASS}>What changed</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {data.content.map((entry) => (
                  <tr key={entry.id}>
                    <th scope="row" className={`${TD_CLASS} whitespace-nowrap text-left font-medium`}>
                      <time dateTime={entry.occurredAt}>{formatDateTime(entry.occurredAt)}</time>
                    </th>
                    <td className={TD_CLASS}>{labelFor(AUDIT_ACTION_LABELS, entry.action)}</td>
                    <td className={`${TD_CLASS} whitespace-nowrap`}>
                      {labelFor(TARGET_LABELS, entry.targetType)}
                      <span className="block"><CopyableId id={entry.targetId} label="record ID" /></span>
                    </td>
                    <td className={`${TD_CLASS} whitespace-nowrap`}>
                      {entry.actorId === null ? "System" : entry.actorId === me?.id ? "You" : <CopyableId id={entry.actorId} label="administrator ID" />}
                    </td>
                    <td className={`${TD_CLASS} max-w-xs break-words`}>{entry.reason ?? "No reason given"}</td>
                    <td className={`${TD_CLASS} max-w-xs break-words`}>{describeChange(entry.details)}</td>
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

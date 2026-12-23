import { useState } from "react";
import EmptyState from "../../components/ui/EmptyState";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import { REPORT_STATUS_LABELS } from "../../lib/labels";
import {
  listReports,
  resolveReport,
  type ContentReport,
  type ReportDecision,
  type ReportStatus,
} from "../../services/adminService";
import { isCode } from "../../services/errors";
import { AdminError, PageHeader } from "./AdminParts";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import { adminErrorMessage } from "./format";
import ReportDetail from "./ReportDetail";
import ReportTable from "./ReportTable";
import { usePageFor } from "./listState";
import { FIELD_CLASS } from "./styles";

const PAGE_SIZE = 20;

interface Decision {
  report: ContentReport;
  decision: ReportDecision;
}

const ReportMgr = () => {
  const toast = useToast();
  const [status, setStatus] = useState<ReportStatus>("OPEN");
  const [page, setPage] = usePageFor(status);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [pending, setPending] = useState<Decision | null>(null);
  // Bumped when the open report changed on the server, so the detail panel refetches it.
  const [detailVersion, setDetailVersion] = useState(0);

  const { data, error, loading, reload } = useAsync(
    (signal) => listReports({ status, page, size: PAGE_SIZE }, signal),
    [status, page],
    { keepPreviousData: true },
  );

  const apply = async ({ report, decision }: Decision, note: string) => {
    try {
      const updated = await resolveReport(report.id, decision, note);
      toast.show(
        updated.status === "RESOLVED" ? "Comment removed and report resolved." : "Report dismissed.",
        "success",
      );
    } catch (err) {
      // Another admin got there first: nothing to retry, so close, explain, and show the real state.
      if (isCode(err, "REPORT_ALREADY_RESOLVED") || isCode(err, "CONCURRENT_UPDATE")) {
        toast.show("This report was already handled by another admin.", "error");
      } else {
        throw err;
      }
    }
    setPending(null);
    setDetailVersion((v) => v + 1);
    reload();
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Reports"
        description="Review reported comments: remove the comment or dismiss the report."
      />

      <div className="flex flex-col gap-1">
        <label htmlFor="report-status" className="text-sm font-medium text-gray-800">Status</label>
        <select
          id="report-status"
          value={status}
          onChange={(event) => {
            setStatus(event.target.value as ReportStatus);
            setSelectedId(null);
          }}
          className={`${FIELD_CLASS} w-48`}
        >
          {Object.entries(REPORT_STATUS_LABELS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
        </select>
      </div>

      {error !== undefined ? (
        <AdminError error={error} onRetry={reload} />
      ) : !data ? (
        <Spinner label="Loading reports" />
      ) : data.content.length === 0 ? (
        <EmptyState title="No reports" description={status === "RESOLVED" ? "No comment has been removed after a report." : `There are no ${REPORT_STATUS_LABELS[status].toLowerCase()} reports.`} />
      ) : (
        <div className="space-y-4" aria-busy={loading}>
          <ReportTable
            reports={data.content}
            caption={`${REPORT_STATUS_LABELS[status]} reports, page ${data.page.number + 1} of ${Math.max(data.page.totalPages, 1)}`}
            selectedId={selectedId}
            onSelect={setSelectedId}
          />
          <Pagination page={data.page} onChange={setPage} />
        </div>
      )}

      {selectedId && (
        <ReportDetail
          reportId={selectedId}
          version={detailVersion}
          onDecide={(report, decision) => setPending({ report, decision })}
          onClose={() => setSelectedId(null)}
        />
      )}

      {pending && (
        <ConfirmDialog
          open
          errorMessage={adminErrorMessage}
          title={pending.decision === "REMOVE_CONTENT" ? "Remove comment" : "Dismiss report"}
          confirmLabel={pending.decision === "REMOVE_CONTENT" ? "Remove comment" : "Dismiss report"}
          danger={pending.decision === "REMOVE_CONTENT"}
          noteLabel="Note (optional, kept in the audit log)"
          onConfirm={(note) => apply(pending, note)}
          onCancel={() => setPending(null)}
        >
          {pending.decision === "REMOVE_CONTENT"
            ? "The reported comment will be removed for everyone, with its replies if it started a thread. This cannot be undone from here."
            : "The comment stays visible and the report is closed as no violation."}
        </ConfirmDialog>
      )}
    </div>
  );
};

export default ReportMgr;

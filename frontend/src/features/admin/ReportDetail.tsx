import type { ReactNode } from "react";
import Button from "../../components/ui/Button";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import {
  getReport,
  type ContentReport,
  type ReportDecision,
} from "../../services/adminService";
import { AdminError, StatusBadge } from "./AdminParts";
import { formatDateTime } from "./format";

interface ReportDetailProps {
  reportId: string;
  /** Bumped by the parent after a 409 so the panel reloads the report from the server. */
  version: number;
  onDecide: (report: ContentReport, decision: ReportDecision) => void;
  onClose: () => void;
}

const Field = ({ label, children }: { label: string; children: ReactNode }) => (
  <div>
    <dt className="text-xs font-semibold uppercase tracking-wide text-gray-700">{label}</dt>
    <dd className="mt-0.5 break-words text-sm text-gray-900">{children}</dd>
  </div>
);

/** Detail panel for one report (GET /admin/reports/{id}) with the two possible decisions. */
const ReportDetail = ({ reportId, version, onDecide, onClose }: ReportDetailProps) => {
  const { data, error, loading, reload } = useAsync(
    (signal) => getReport(reportId, signal),
    [reportId, version],
    { keepPreviousData: true },
  );

  return (
    <section aria-labelledby="report-detail-title" className="space-y-4 rounded-xl border border-gray-200 bg-white p-5">
      <div className="flex items-center justify-between gap-3">
        <h2 id="report-detail-title" className="text-lg font-semibold text-gray-900">Report details</h2>
        <Button variant="ghost" size="sm" onClick={onClose}>Close</Button>
      </div>

      {error !== undefined ? (
        <AdminError error={error} onRetry={reload} />
      ) : loading || !data ? (
        <Spinner label="Loading report" />
      ) : (
        <>
          <dl className="grid gap-4 sm:grid-cols-2">
            <Field label="Status"><StatusBadge status={data.status} /></Field>
            <Field label="Reported at">{formatDateTime(data.createdAt)}</Field>
            <Field label="Comment">{data.commentExcerpt ?? "-"}</Field>
            <Field label="Reason given">{data.reason ?? "-"}</Field>
            <Field label="Comment author (user id)">{data.commentAuthorId ?? "-"}</Field>
            <Field label="Reporter (user id)">{data.reporterId ?? "-"}</Field>
            <Field label="Course id">{data.courseId ?? "-"}</Field>
            <Field label="Resolved at">{formatDateTime(data.resolvedAt)}</Field>
          </dl>
          {data.status === "OPEN" ? (
            <div className="flex flex-wrap gap-3">
              <Button variant="secondary" onClick={() => onDecide(data, "DISMISS")}>
                Dismiss report
              </Button>
              <Button variant="danger" onClick={() => onDecide(data, "REMOVE_CONTENT")}>
                Remove comment
              </Button>
            </div>
          ) : (
            <p className="text-sm text-gray-700">This report has already been handled.</p>
          )}
        </>
      )}
    </section>
  );
};

export default ReportDetail;

import Button from "../../components/ui/Button";
import type { ContentReport } from "../../services/adminService";
import { StatusBadge, TableScroll } from "./AdminParts";
import { formatDateTime } from "./format";
import { TD_CLASS, TH_CLASS } from "./styles";

interface ReportTableProps {
  reports: ContentReport[];
  caption: string;
  selectedId: string | null;
  onSelect: (id: string) => void;
}

/** Read-only list of reports; "Review" opens the detail panel where the decision is made. */
const ReportTable = ({ reports, caption, selectedId, onSelect }: ReportTableProps) => (
  <TableScroll label="Reports">
    <table className="min-w-full divide-y divide-gray-200">
      <caption className="sr-only">{caption}</caption>
      <thead className="bg-gray-50">
        <tr>
          <th scope="col" className={TH_CLASS}>Reported</th>
          <th scope="col" className={TH_CLASS}>Comment</th>
          <th scope="col" className={TH_CLASS}>Reason</th>
          <th scope="col" className={TH_CLASS}>Status</th>
          <th scope="col" className={TH_CLASS}>Action</th>
        </tr>
      </thead>
      <tbody className="divide-y divide-gray-100">
        {reports.map((report) => (
          <tr key={report.id} className={report.id === selectedId ? "bg-blue-50" : undefined}>
            <th scope="row" className={`${TD_CLASS} whitespace-nowrap text-left font-medium`}>
              {formatDateTime(report.createdAt)}
            </th>
            <td className={`${TD_CLASS} max-w-xs break-words`}>{report.commentExcerpt ?? "Not available"}</td>
            <td className={`${TD_CLASS} max-w-xs break-words`}>{report.reason ?? "No reason given"}</td>
            <td className={TD_CLASS}><StatusBadge status={report.status} /></td>
            <td className={TD_CLASS}>
              <Button
                size="sm"
                variant="secondary"
                aria-label={`Review report from ${formatDateTime(report.createdAt)}`}
                onClick={() => onSelect(report.id)}
              >
                Review
              </Button>
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  </TableScroll>
);

export default ReportTable;

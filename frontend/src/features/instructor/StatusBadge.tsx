import type { CourseStatus } from "../../services/instructorService";

// The label is always text, so the status never depends on colour alone.
const STYLES: Record<CourseStatus, string> = {
  DRAFT: "bg-gray-100 text-gray-800 border-gray-400",
  PUBLISHED: "bg-green-50 text-green-900 border-green-600",
  HIDDEN: "bg-amber-50 text-amber-900 border-amber-600",
};

const LABELS: Record<CourseStatus, string> = {
  DRAFT: "Draft",
  PUBLISHED: "Published",
  HIDDEN: "Hidden",
};

const StatusBadge = ({ status }: { status: CourseStatus }) => (
  <span
    className={`inline-block rounded-full border px-2.5 py-0.5 text-xs font-semibold ${STYLES[status]}`}
  >
    {LABELS[status]}
  </span>
);

export default StatusBadge;

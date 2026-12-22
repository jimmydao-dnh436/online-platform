import type { ReactNode } from "react";
import Button from "../../components/ui/Button";
import { ACCOUNT_STATUS_LABELS, CATEGORY_STATUS_LABELS, COURSE_STATUS_LABELS, REPORT_STATUS_LABELS, labelFor } from "../../lib/labels";
import { ApiError } from "../../services/errors";
import { adminErrorMessage } from "./format";

/** Page title block shared by every admin page. */
export const PageHeader = ({
  title,
  description,
  action,
}: {
  title: string;
  description: string;
  action?: ReactNode;
}) => (
  <div className="flex flex-wrap items-start justify-between gap-3">
    <div>
      <h1 className="text-3xl font-bold text-gray-900">{title}</h1>
      <p className="mt-1 text-gray-600">{description}</p>
    </div>
    {action}
  </div>
);

/**
 * Error box for a failed load or action. It differs from components/ui/ErrorMessage only in using
 * adminErrorMessage, which words a bare 403 in a friendly way.
 */
export const AdminError = ({
  error,
  onRetry,
}: {
  error: unknown;
  onRetry?: () => void;
}) => {
  const correlationId = error instanceof ApiError && error.status >= 500 ? error.correlationId : undefined;
  return (
    <div role="alert" className="rounded-lg border border-red-300 bg-red-50 p-4 text-red-800">
      <p>{adminErrorMessage(error)}</p>
      {correlationId && <p className="mt-1 text-xs">Reference: {correlationId}</p>}
      {onRetry && (
        <Button variant="secondary" size="sm" className="mt-3" onClick={onRetry}>
          Try again
        </Button>
      )}
    </div>
  );
};

/**
 * Horizontal scroll container for wide tables, so a table never widens the page (375px phones,
 * 200% text zoom). `tabIndex=0` plus a label lets keyboard users scroll it.
 */
export const TableScroll = ({
  label,
  children,
}: {
  label: string;
  children: ReactNode;
}) => (
  <div
    role="region"
    aria-label={label}
    tabIndex={0}
    className="overflow-x-auto rounded-xl border border-gray-200 bg-white focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600"
  >
    {children}
  </div>
);

const BADGE_TONES = {
  green: "bg-green-100 text-green-900",
  red: "bg-red-100 text-red-900",
  amber: "bg-amber-100 text-amber-900",
  gray: "bg-gray-100 text-gray-800",
  blue: "bg-blue-100 text-blue-900",
};

export type BadgeTone = keyof typeof BADGE_TONES;

/** Status pill. Text is always shown, so colour is never the only signal. */
export const Badge = ({ tone, children }: { tone: BadgeTone; children: ReactNode }) => (
  <span className={`inline-block rounded-full px-2.5 py-0.5 text-xs font-medium ${BADGE_TONES[tone]}`}>
    {children}
  </span>
);

const STATUS_TONES: Record<string, BadgeTone> = {
  ACTIVE: "green",
  LOCKED: "red",
  PUBLISHED: "green",
  HIDDEN: "amber",
  DRAFT: "gray",
  OPEN: "amber",
  RESOLVED: "green",
  DISMISSED: "gray",
  PUBLIC: "green",
  PRIVATE: "amber",
};

const STATUS_LABELS: Record<string, string> = {
  ...ACCOUNT_STATUS_LABELS,
  ...CATEGORY_STATUS_LABELS,
  ...COURSE_STATUS_LABELS,
  ...REPORT_STATUS_LABELS,
};

export const StatusBadge = ({ status }: { status: string }) => (
  <Badge tone={STATUS_TONES[status] ?? "gray"}>{labelFor(STATUS_LABELS, status)}</Badge>
);

import { useLayoutEffect, useRef, type ReactNode } from "react";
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
 * Container for the admin tables. Wide tables scroll inside it, so they never widen the page; on phones the
 * `stack-table` styles (index.css) turn every row into a card. `tabIndex=0` plus a label lets keyboard users scroll it.
 */
export const TableScroll = ({
  label,
  children,
}: {
  label: string;
  children: ReactNode;
}) => {
  const ref = useRef<HTMLDivElement>(null);
  // Copies each column heading onto its cells for the card layout, so the labels cannot drift from the headings.
  // The roles are set explicitly because browsers drop table semantics once the CSS display of a table changes.
  useLayoutEffect(() => {
    const table = ref.current?.querySelector("table");
    if (!table) return;
    table.setAttribute("role", "table");
    table.querySelectorAll("thead, tbody").forEach((group) => group.setAttribute("role", "rowgroup"));
    table.querySelectorAll("tr").forEach((row) => row.setAttribute("role", "row"));
    const headings = [...table.querySelectorAll("thead th")].map((cell) => {
      cell.setAttribute("role", "columnheader");
      return cell.textContent ?? "";
    });
    table.querySelectorAll("tbody tr").forEach((row) =>
      [...row.children].forEach((cell, index) => {
        cell.setAttribute("role", cell.tagName === "TH" ? "rowheader" : "cell");
        cell.setAttribute("data-label", headings[index] ?? "");
      }),
    );
  });
  return (
    <div
      ref={ref}
      role="region"
      aria-label={label}
      tabIndex={0}
      className="stack-table overflow-x-auto rounded-xl border border-gray-200 bg-white focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600"
    >
      {children}
    </div>
  );
};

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

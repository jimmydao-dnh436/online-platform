import { ChevronLeft, ChevronRight } from "lucide-react";
import type { Page } from "../services/interfaces";

interface TableFooterProps {
  page: Page | null;
  itemLabel: string;
  onPageChange: (nextPage: number) => void; // 0-based page index
}

// Builds 1-based page items like [1, 2, 3, "…", 16]
const getVisiblePages = (current: number, total: number): (number | "…")[] => {
  if (total <= 5) {
    return Array.from({ length: total }, (_, i) => i + 1);
  }
  if (current <= 3) {
    return [1, 2, 3, "…", total];
  }
  if (current >= total - 2) {
    return [1, "…", total - 2, total - 1, total];
  }
  return [1, "…", current - 1, current, current + 1, "…", total];
};

const TableFooter = ({ page, itemLabel, onPageChange }: TableFooterProps) => {
  if (!page) return null;

  const { number, size, totalElements, totalPages } = page;
  const start = totalElements === 0 ? 0 : number * size + 1;
  const end = Math.min((number + 1) * size, totalElements);

  const current1Based = number + 1;
  const pageItems = getVisiblePages(current1Based, Math.max(totalPages, 1));

  const canPrev = number > 0;
  const canNext = number < totalPages - 1;

  const baseBtn =
    "inline-flex size-9 shrink-0 items-center justify-center rounded-lg text-[13px] leading-4 font-semibold transition-colors";

  return (
    <div className="flex h-16 items-center justify-between px-6 py-3.5">
      <p className="text-[13px] leading-[18px] text-[#64748b] whitespace-nowrap">
        {totalElements === 0
          ? `Showing 0 of 0 ${itemLabel}`
          : `Showing ${start}–${end} of ${totalElements} ${itemLabel}`}
      </p>

      <div className="flex items-center gap-1.5">
        <button
          type="button"
          onClick={() => onPageChange(number - 1)}
          disabled={!canPrev}
          aria-label="Previous page"
          className={`${baseBtn} border border-[#e2e8f0] bg-white text-[#17223b] ${
            canPrev ? "hover:bg-slate-50 cursor-pointer" : "opacity-50 cursor-not-allowed"
          }`}
        >
          <ChevronLeft size={16} />
        </button>

        {pageItems.map((item, idx) =>
          item === "…" ? (
            <span
              key={`ellipsis-${idx}`}
              className="px-1 text-[13px] leading-4 text-[#64748b]"
            >
              …
            </span>
          ) : (
            <button
              key={item}
              type="button"
              onClick={() => onPageChange(item - 1)}
              className={
                item === current1Based
                  ? `${baseBtn} bg-[#4f46e5] text-white cursor-default`
                  : `${baseBtn} border border-[#e2e8f0] bg-white text-[#17223b] hover:bg-slate-50 cursor-pointer`
              }
            >
              {item}
            </button>
          )
        )}

        <button
          type="button"
          onClick={() => onPageChange(number + 1)}
          disabled={!canNext}
          aria-label="Next page"
          className={`${baseBtn} border border-[#e2e8f0] bg-white text-[#17223b] ${
            canNext ? "hover:bg-slate-50 cursor-pointer" : "opacity-50 cursor-not-allowed"
          }`}
        >
          <ChevronRight size={16} />
        </button>
      </div>
    </div>
  );
};

export default TableFooter;
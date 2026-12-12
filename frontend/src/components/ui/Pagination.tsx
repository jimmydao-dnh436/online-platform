import type { PageMeta } from "../../services/pagination";
import Button from "./Button";

interface PaginationProps {
  page: PageMeta;
  /** Receives the new zero-based page index. */
  onChange: (page: number) => void;
}

const Pagination = ({ page, onChange }: PaginationProps) => {
  // Nothing to navigate when everything fits on one page.
  if (page.totalPages <= 1) return null;

  return (
    <nav aria-label="Pagination" className="flex items-center justify-center gap-4">
      <Button
        variant="secondary"
        size="sm"
        disabled={page.number <= 0}
        onClick={() => onChange(page.number - 1)}
      >
        Previous
      </Button>
      {/* Shown 1-based to people; the API index is 0-based. */}
      <span className="text-sm text-gray-700" aria-live="polite">
        Page {page.number + 1} of {page.totalPages}
      </span>
      <Button
        variant="secondary"
        size="sm"
        disabled={page.number + 1 >= page.totalPages}
        onClick={() => onChange(page.number + 1)}
      >
        Next
      </Button>
    </nav>
  );
};

export default Pagination;

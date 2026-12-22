import { useState } from "react";
import Button from "../../components/ui/Button";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import EmptyState from "../../components/ui/EmptyState";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import {
  changeCategoryVisibility,
  listCategories,
  type AdminCategory,
  type CategoryStatus,
} from "../../services/adminService";
import { AdminError, PageHeader, StatusBadge, TableScroll } from "./AdminParts";
import CategoryForm from "./CategoryForm";
import { adminErrorMessage, formatDateTime } from "./format";
import { usePageFor, usePatchedRows } from "./listState";
import { FIELD_CLASS, TD_CLASS, TH_CLASS } from "./styles";

const PAGE_SIZE = 20;

const CategoryMgr = () => {
  const toast = useToast();
  const [visibility, setVisibility] = useState<CategoryStatus | "">("");
  const [page, setPage] = usePageFor(visibility);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [hiding, setHiding] = useState<AdminCategory | null>(null);

  const { data, error, loading, reload } = useAsync(
    (signal) => listCategories({ visibility, page, size: PAGE_SIZE }, signal),
    [visibility, page],
    { keepPreviousData: true },
  );
  const { rows, patch } = usePatchedRows<AdminCategory>(data);

  const toggle = async (category: AdminCategory) => {
    const target: CategoryStatus = category.status === "PUBLIC" ? "PRIVATE" : "PUBLIC";
    setBusyId(category.id);
    try {
      patch(await changeCategoryVisibility(category.id, target));
      toast.show(`"${category.title}" is now ${target === "PUBLIC" ? "public" : "private"}.`, "success");
      reload();
    } catch (err) {
      toast.show(adminErrorMessage(err), "error");
    } finally {
      setBusyId(null);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Categories"
        description="Categories are never deleted. Make one private to hide its courses from the catalogue."
      />

      <CategoryForm
        onCreated={(title) => {
          toast.show(`Category "${title}" created.`, "success");
          reload();
        }}
      />

      <div className="flex flex-col gap-1">
        <label htmlFor="category-visibility" className="text-sm font-medium text-gray-800">Visibility</label>
        <select
          id="category-visibility"
          value={visibility}
          onChange={(e) => setVisibility(e.target.value as CategoryStatus | "")}
          className={`${FIELD_CLASS} w-48`}
        >
          <option value="">All</option>
          <option value="PUBLIC">Public</option>
          <option value="PRIVATE">Private</option>
        </select>
      </div>

      {error !== undefined ? (
        <AdminError error={error} onRetry={reload} />
      ) : !data ? (
        <Spinner label="Loading categories" />
      ) : rows.length === 0 ? (
        <EmptyState title="No categories" description="Create the first category with the form above." />
      ) : (
        <div className="space-y-4" aria-busy={loading}>
          <TableScroll label="Categories">
            <table className="min-w-full divide-y divide-gray-200">
              <caption className="sr-only">
                Categories, page {data.page.number + 1} of {Math.max(data.page.totalPages, 1)}
              </caption>
              <thead className="bg-gray-50">
                <tr>
                  <th scope="col" className={TH_CLASS}>Title</th>
                  <th scope="col" className={TH_CLASS}>Description</th>
                  <th scope="col" className={TH_CLASS}>Visibility</th>
                  <th scope="col" className={TH_CLASS}>Created</th>
                  <th scope="col" className={TH_CLASS}>Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {rows.map((category) => (
                  <tr key={category.id}>
                    <th scope="row" className={`${TD_CLASS} text-left font-medium`}>{category.title}</th>
                    <td className={`${TD_CLASS} max-w-xs break-words`}>{category.description ?? "No description"}</td>
                    <td className={TD_CLASS}><StatusBadge status={category.status} /></td>
                    <td className={`${TD_CLASS} whitespace-nowrap`}>{formatDateTime(category.createdAt)}</td>
                    <td className={TD_CLASS}>
                      <Button
                        size="sm"
                        variant="secondary"
                        loading={busyId === category.id}
                        disabled={busyId !== null}
                        aria-label={`${category.status === "PUBLIC" ? "Make private" : "Make public"}: ${category.title}`}
                        onClick={() => { if (category.status === "PUBLIC") setHiding(category); else void toggle(category); }}
                      >
                        {category.status === "PUBLIC" ? "Make private" : "Make public"}
                      </Button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
          <Pagination page={data.page} onChange={setPage} />
        </div>
      )}

      {hiding && (
        <ConfirmDialog open danger title={`Make “${hiding.title}” private?`} confirmLabel="Make private"
          onCancel={() => setHiding(null)}
          onConfirm={() => { const category = hiding; setHiding(null); void toggle(category); }}>
          <p>Courses in this category disappear from the catalogue, and new courses cannot use it.</p>
          <p className="mt-2">
            While it is private, nobody can enrol in those courses, start their assessments or download them for
            offline use, and no announcements or reminders are sent. Enrolled learners keep access to the lessons.
          </p>
        </ConfirmDialog>
      )}
    </div>
  );
};

export default CategoryMgr;

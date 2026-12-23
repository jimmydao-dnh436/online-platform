import { useState } from "react";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import {
  changeCourseVisibility,
  searchCourses,
  type AdminCourse,
  type CourseStatus,
} from "../../services/adminService";
import { ApiError } from "../../services/errors";
import { AdminError, PageHeader, StatusBadge, TableScroll } from "./AdminParts";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import { adminErrorMessage } from "./format";
import { usePageFor, usePatchedRows } from "./listState";
import { FIELD_CLASS, TD_CLASS, TH_CLASS } from "./styles";
import { useDebouncedValue } from "./useDebouncedValue";

const PAGE_SIZE = 20;

interface PendingChange {
  course: AdminCourse;
  target: "HIDDEN" | "PUBLISHED";
}

const CourseMgr = () => {
  const toast = useToast();
  const [query, setQuery] = useState("");
  const [status, setStatus] = useState<CourseStatus | "">("");
  const [pending, setPending] = useState<PendingChange | null>(null);

  const q = useDebouncedValue(query.trim());
  const [page, setPage] = usePageFor(`${q}|${status}`);

  const { data, error, loading, reload } = useAsync(
    (signal) => searchCourses({ q, status, page, size: PAGE_SIZE }, signal),
    [q, status, page],
    { keepPreviousData: true },
  );
  const { rows, patch } = usePatchedRows<AdminCourse>(data);

  const applyChange = async (change: PendingChange, note: string) => {
    try {
      const updated = await changeCourseVisibility(change.course.id, change.target, note);
      patch(updated);
      toast.show(
        `"${updated.title}" is now ${updated.status === "HIDDEN" ? "hidden" : "visible to learners again"}.`,
        "success",
      );
      setPending(null);
      reload();
    } catch (err) {
      // 409 (COURSE_NOT_HIDDEN_BY_ADMIN, INVALID_VISIBILITY_CHANGE, COURSE_VERSION_CONFLICT, ...) and
      // 404 mean the course is not in the state this row showed. Retrying cannot help, so close the
      // dialog, say why, and reload to show the real state.
      if (err instanceof ApiError && (err.status === 409 || err.status === 404)) {
        toast.show(adminErrorMessage(err), "error");
        setPending(null);
        reload();
        return;
      }
      throw err;
    }
  };

  const filtering = q !== "" || status !== "";

  return (
    <div className="space-y-6">
      <PageHeader
        title="Courses"
        description="Hide a published course that breaks the rules, or restore one an administrator hid."
      />

      <form
        role="search"
        aria-label="Filter courses"
        className="flex flex-wrap items-end gap-4"
        onSubmit={(event) => event.preventDefault()}
      >
        <div className="flex min-w-48 flex-1 flex-col gap-1">
          <label htmlFor="course-search" className="text-sm font-medium text-gray-800">
            Search
          </label>
          <input
            id="course-search"
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Course title"
            className={FIELD_CLASS}
          />
        </div>
        <div className="flex flex-col gap-1">
          <label htmlFor="course-status" className="text-sm font-medium text-gray-800">
            Status
          </label>
          <select
            id="course-status"
            value={status}
            onChange={(event) => setStatus(event.target.value as CourseStatus | "")}
            className={FIELD_CLASS}
          >
            <option value="">All</option>
            <option value="PUBLISHED">Published</option>
            <option value="HIDDEN">Hidden</option>
            <option value="DRAFT">Draft</option>
          </select>
        </div>
      </form>

      {error !== undefined ? (
        <AdminError error={error} onRetry={reload} />
      ) : !data ? (
        <Spinner label="Loading courses" />
      ) : rows.length === 0 ? (
        <EmptyState
          title={filtering ? "No courses match" : "No courses yet"}
          description={filtering ? "Try a different search or status." : undefined}
        />
      ) : (
        <div className="space-y-4" aria-busy={loading}>
          <TableScroll label="Courses">
            <table className="min-w-full divide-y divide-gray-200">
              <caption className="sr-only">
                Courses, page {data.page.number + 1} of {Math.max(data.page.totalPages, 1)}
              </caption>
              <thead className="bg-gray-50">
                <tr>
                  <th scope="col" className={TH_CLASS}>Title</th>
                  <th scope="col" className={TH_CLASS}>Owner</th>
                  <th scope="col" className={TH_CLASS}>Status</th>
                  <th scope="col" className={TH_CLASS}>Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {rows.map((course) => (
                  <tr key={course.id}>
                    <th scope="row" className={`${TD_CLASS} text-left font-medium`}>{course.title}</th>
                    <td className={TD_CLASS}>{course.ownerName ?? "Not available"}</td>
                    <td className={TD_CLASS}><StatusBadge status={course.status} /></td>
                    <td className={TD_CLASS}>
                      {course.status === "PUBLISHED" && (
                        <Button
                          size="sm"
                          variant="danger"
                          aria-label={`Hide course ${course.title}`}
                          onClick={() => setPending({ course, target: "HIDDEN" })}
                        >
                          Hide
                        </Button>
                      )}
                      {course.status === "HIDDEN" && course.hiddenByAdmin && (
                        <Button
                          size="sm"
                          variant="secondary"
                          aria-label={`Restore course ${course.title}`}
                          onClick={() => setPending({ course, target: "PUBLISHED" })}
                        >
                          Restore
                        </Button>
                      )}
                      {course.status === "HIDDEN" && !course.hiddenByAdmin && (
                        <span className="text-sm text-gray-600">Hidden by its owner</span>
                      )}
                      {course.status === "DRAFT" && (
                        <span className="text-sm text-gray-600">Not published</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
          <Pagination page={data.page} onChange={setPage} />
        </div>
      )}

      {pending && (
        <ConfirmDialog
          open
          errorMessage={adminErrorMessage}
          title={pending.target === "HIDDEN" ? "Hide course" : "Restore course"}
          confirmLabel={pending.target === "HIDDEN" ? "Hide course" : "Restore course"}
          danger={pending.target === "HIDDEN"}
          noteLabel="Reason (optional, kept in the audit log)"
          onConfirm={(note) => applyChange(pending, note)}
          onCancel={() => setPending(null)}
        >
          {pending.target === "HIDDEN" ? (
            <>
              <p>
                &quot;{pending.course.title}&quot; will disappear from the catalogue and its owner will be
                told it was hidden by an administrator.
              </p>
              <p className="mt-2">
                While it is hidden, nobody can enrol, start an assessment or download it for offline use, and no
                announcements or reminders are sent. Enrolled learners can still open its lessons.
              </p>
            </>
          ) : (
            <p>
              &quot;{pending.course.title}&quot; will be published again. Its owner can hide it again.
            </p>
          )}
        </ConfirmDialog>
      )}
    </div>
  );
};

export default CourseMgr;

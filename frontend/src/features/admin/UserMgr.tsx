import { useState } from "react";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import { ROLE_LABELS, labelFor } from "../../lib/labels";
import { useAuth } from "../../useAuth";
import {
  changeUserStatus,
  searchUsers,
  type AccountStatus,
  type AdminUser,
} from "../../services/adminService";
import { isCode } from "../../services/errors";
import { AdminError, PageHeader, StatusBadge, TableScroll } from "./AdminParts";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import { adminErrorMessage, formatDateTime } from "./format";
import { usePageFor, usePatchedRows } from "./listState";
import { FIELD_CLASS, TD_CLASS, TH_CLASS } from "./styles";
import { useDebouncedValue } from "./useDebouncedValue";

const PAGE_SIZE = 20;

interface PendingChange {
  user: AdminUser;
  target: AccountStatus;
}

const UserMgr = () => {
  const { user: me } = useAuth();
  const toast = useToast();
  const [query, setQuery] = useState("");
  const [status, setStatus] = useState<AccountStatus | "">("");
  const [pending, setPending] = useState<PendingChange | null>(null);

  // The request waits for typing to pause; the filter key resets the page to the first one.
  const q = useDebouncedValue(query.trim());
  const [page, setPage] = usePageFor(`${q}|${status}`);

  const { data, error, loading, reload } = useAsync(
    (signal) => searchUsers({ q, status, page, size: PAGE_SIZE }, signal),
    [q, status, page],
    { keepPreviousData: true },
  );
  const { rows, patch } = usePatchedRows<AdminUser>(data);

  // The backend refuses both cases (CANNOT_LOCK_SELF / CANNOT_LOCK_ADMIN) and stays the authority;
  // the UI only avoids offering a button that is certain to fail.
  const protectionReason = (user: AdminUser): string | null => {
    if (user.id === me?.id) return "You cannot change your own account.";
    if (user.platformRole === "ADMIN") return "Administrator accounts cannot be locked.";
    return null;
  };

  const applyChange = async (change: PendingChange, note: string) => {
    try {
      const updated = await changeUserStatus(change.user.id, change.target, note);
      patch(updated);
      toast.show(
        `${updated.username} is now ${updated.status === "LOCKED" ? "locked" : "active"}.`,
        "success",
      );
      setPending(null);
      reload();
    } catch (err) {
      // A vanished user or a protected account will not succeed on retry: close and show it as a
      // page-level toast. Anything else stays inside the dialog so the admin can retry.
      if (isCode(err, "USER_NOT_FOUND") || isCode(err, "CANNOT_LOCK_SELF") || isCode(err, "CANNOT_LOCK_ADMIN")) {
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
        title="Users"
        description="Find an account and lock or unlock access to the platform."
      />

      <form
        role="search"
        aria-label="Filter users"
        className="flex flex-wrap items-end gap-4"
        onSubmit={(event) => event.preventDefault()}
      >
        <div className="flex min-w-48 flex-1 flex-col gap-1">
          <label htmlFor="user-search" className="text-sm font-medium text-gray-800">
            Search
          </label>
          <input
            id="user-search"
            type="search"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
            placeholder="Username, email or name"
            className={FIELD_CLASS}
          />
        </div>
        <div className="flex flex-col gap-1">
          <label htmlFor="user-status" className="text-sm font-medium text-gray-800">
            Status
          </label>
          <select
            id="user-status"
            value={status}
            onChange={(event) => setStatus(event.target.value as AccountStatus | "")}
            className={FIELD_CLASS}
          >
            <option value="">All</option>
            <option value="ACTIVE">Active</option>
            <option value="LOCKED">Locked</option>
          </select>
        </div>
      </form>

      {error !== undefined ? (
        <AdminError error={error} onRetry={reload} />
      ) : !data ? (
        <Spinner label="Loading users" />
      ) : rows.length === 0 ? (
        <EmptyState
          title={filtering ? "No users match" : "No users yet"}
          description={filtering ? "Try a different search or status." : undefined}
        />
      ) : (
        <div className="space-y-4" aria-busy={loading}>
          <TableScroll label="Users">
            <table className="min-w-full divide-y divide-gray-200">
              <caption className="sr-only">
                User accounts, page {data.page.number + 1} of {Math.max(data.page.totalPages, 1)}
              </caption>
              <thead className="bg-gray-50">
                <tr>
                  <th scope="col" className={TH_CLASS}>Username</th>
                  <th scope="col" className={TH_CLASS}>Email</th>
                  <th scope="col" className={TH_CLASS}>Display name</th>
                  <th scope="col" className={TH_CLASS}>Role</th>
                  <th scope="col" className={TH_CLASS}>Status</th>
                  <th scope="col" className={TH_CLASS}>Created</th>
                  <th scope="col" className={TH_CLASS}>Action</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-gray-100">
                {rows.map((user) => {
                  const blocked = protectionReason(user);
                  const target: AccountStatus = user.status === "LOCKED" ? "ACTIVE" : "LOCKED";
                  const verb = target === "LOCKED" ? "Lock" : "Unlock";
                  return (
                    <tr key={user.id}>
                      <th scope="row" className={`${TD_CLASS} text-left font-medium`}>{user.username}</th>
                      <td className={`${TD_CLASS} break-all`}>{user.email}</td>
                      <td className={TD_CLASS}>{user.displayName}</td>
                      <td className={TD_CLASS}>{labelFor(ROLE_LABELS, user.platformRole)}</td>
                      <td className={TD_CLASS}><StatusBadge status={user.status} /></td>
                      <td className={`${TD_CLASS} whitespace-nowrap`}>{formatDateTime(user.createdAt)}</td>
                      <td className={TD_CLASS}>
                        <Button
                          size="sm"
                          variant={target === "LOCKED" ? "danger" : "secondary"}
                          disabled={blocked !== null}
                          title={blocked ?? undefined}
                          aria-label={`${verb} ${user.username}${blocked ? ` (${blocked})` : ""}`}
                          onClick={() => setPending({ user, target })}
                        >
                          {verb}
                        </Button>
                      </td>
                    </tr>
                  );
                })}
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
          title={`${pending.target === "LOCKED" ? "Lock" : "Unlock"} account`}
          confirmLabel={pending.target === "LOCKED" ? "Lock account" : "Unlock account"}
          danger={pending.target === "LOCKED"}
          noteLabel="Reason (optional, kept in the audit log)"
          onConfirm={(note) => applyChange(pending, note)}
          onCancel={() => setPending(null)}
        >
          {pending.target === "LOCKED"
            ? `${pending.user.username} will be signed out and will not be able to log in until the account is unlocked.`
            : `${pending.user.username} will be able to log in again.`}
        </ConfirmDialog>
      )}
    </div>
  );
};

export default UserMgr;

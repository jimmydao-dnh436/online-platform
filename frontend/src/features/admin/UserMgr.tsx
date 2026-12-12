import { useEffect, useState } from "react";
import { apiFetch } from "../../services/api";
import type { ProfileResponse, Page, PageResponse } from "../../services/interfaces";
import SearchBar from "../../components/SearchBar";
import StatusFilter from "../../components/StatusFilter";
import { useAuth } from "../../Context";
import { Lock, Unlock } from "lucide-react";
import TableFooter from "../../components/TableFooter";

const gridLayout =
    "grid grid-cols-[minmax(200px,1.3fr)_minmax(200px,1.5fr)_110px_110px_140px_120px] items-center gap-6 px-5";

const pillShape =
    "inline-flex items-center rounded-full px-2.5 py-[5px] text-[11px] leading-[13px] font-semibold";

const formatDate = (iso: string) =>
  new Date(iso).toLocaleDateString("en-US", {
    month: "short",
    day: "numeric",
    year: "numeric",
  });

const columns = [
    "USER",
    "EMAIL",
    "ROLE",
    "STATUS",
    "CREATED",
    "ACTION",
];

const userStatusOptions = [
  { label: "Active", value: "ACTIVE" },
  { label: "Locked", value: "LOCKED" },
];

const UserMgr = () => {
    const [users, setUsers] = useState<ProfileResponse[]>([]);
    const [searchQuery, setSearchQuery] = useState("");
    const [submittedQuery, setSubmittedQuery] = useState("");
    const [updatingId, setUpdatingId] = useState<string | null>(null);
    const [statusFilter, setStatusFilter] = useState(""); // "" | "ACTIVE" | "LOCKED"
    const [currentPage, setCurrentPage] = useState(0); // 0-based for backend
    const [pageInfo, setPageInfo] = useState<Page | null>(null);

    const { user: currentUser } = useAuth();

    const handleToggleStatus = async (user: ProfileResponse) => {
        const nextStatus = user.status === "ACTIVE" ? "LOCKED" : "ACTIVE";
        setUpdatingId(user.id);

        try {
            const response = await apiFetch(`/admin/users/${user.id}/status`, {
            method: "PATCH",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ status: nextStatus }),
            });

            if (!response.ok) return;

            const updatedUser: ProfileResponse = await response.json();
            setUsers((prev) =>
            prev.map((u) => (u.id === updatedUser.id ? updatedUser : u))
            );
        } finally {
            setUpdatingId(null);
        }
    };
            

    useEffect(() => {
        const timeoutId = window.setTimeout(() => {
            setSubmittedQuery(searchQuery.trim());
            setCurrentPage(0);
        }, 250);

        return () => window.clearTimeout(timeoutId);
    }, [searchQuery]);

    useEffect(() => {
        let isActive = true;

        const fetchUsers = async () => {
            try {
                const params = new URLSearchParams();
                if (submittedQuery) {
                    params.set("q", submittedQuery);
                }
                if (statusFilter) {
                    params.set("status", statusFilter);
                }
                params.set("page", String(currentPage));
                params.set("size", "8");
                const queryString = params.toString();
                const endpoint = queryString ? `/admin/users?${queryString}` : "/admin/users";
                const response = await apiFetch(endpoint);
                if (!response.ok) return;
                const data: PageResponse<ProfileResponse> = await response.json();

                if (isActive) {
                    setUsers(data.content);
                    setPageInfo(data.page);
                }
            } catch {
                // Preserve current view if the request fails
            }
        };

        fetchUsers();

        return () => {
            isActive = false;
        };
    }, [submittedQuery, statusFilter, currentPage]);

    return (
        <div className="space-y-6">
            <p className="text-sm text-muted-foreground">Admin &gt; Users</p>
            <div>
                <h1 className="text-3xl font-bold">Users</h1>
                <p className="text-muted-foreground mt-1">
                    Find an account and lock or unlock access to the platform.
                </p>
            </div>

            <div className="flex items-center gap-3">
                <SearchBar
                    placeholder="Search by username, name, or email"
                    value={searchQuery}
                    onChange={setSearchQuery}
                    onSubmit={(value) => setSubmittedQuery(value.trim())}
                />

                <StatusFilter
                    value={statusFilter}
                    onChange={(val) => {
                        setStatusFilter(val);
                        setCurrentPage(0);
                    }}
                    options={userStatusOptions}
                />
            </div>


            <div className="rounded-xl border border-[#e2e8f0] bg-white">
                <div className="w-full min-w-0 overflow-x-auto">
                    <div className="min-w-225">

                        <div className={`${gridLayout} h-15 border-y border-slate-200 bg-slate-100`}>

                        {columns.map((column) => (
                            <div
                            key={column}
                            className="min-w-0 text-[14px] font-semibold tracking-[0.3px] text-slate-500 whitespace-nowrap"
                            >
                            {column}
                            </div>
                        ))}

                        </div>
                        <div>
                            {users.map((user) => {
                            const isProtected = user.platformRole === "ADMIN" || currentUser?.id === user.id;
                            const isBusy = updatingId === user.id;
                            return (<div
                                    key={user.id} className={`${gridLayout} h-15 border-b border-slate-200`}>
                                    <div className="flex flex-col gap-0.5 min-w-0">
                                        <div className="flex items-center gap-2">
                                            <span className="text-[14px] leading-5 font-semibold text-[#17223b] truncate">
                                            {user.displayName}
                                            </span>
                                            {currentUser?.id === user.id && (
                                            <span className="rounded-full bg-[#f1f5f9] px-2.5 py-[5px] text-[11px] leading-[13px] font-semibold text-[#64748b]">
                                                You
                                            </span>
                                            )}
                                        </div>
                                        <span className="text-[12px] leading-4 text-[#64748b] truncate">
                                            @{user.username}
                                        </span>
                                    </div>
                                    <div className="text-[13px] leading-[18px] text-[#17223b] truncate">
                                        {user.email}
                                    </div>
                                    <div>
                                        <span
                                            className={`${pillShape} ${
                                            user.platformRole === "ADMIN"
                                                ? "bg-[#eef2ff] text-[#4f46e5]"
                                                : "bg-[#f1f5f9] text-[#64748b]"
                                            }`}
                                        >
                                            {user.platformRole === "ADMIN" ? "Admin" : "User"}
                                        </span>
                                    </div>

                                    <div>
                                        <span
                                            className={`${pillShape} ${
                                            user.status === "ACTIVE"
                                                ? "bg-[#f0fdf4] text-[#15803d]"
                                                : "bg-[#fef2f2] text-[#b91c1c]"
                                            }`}
                                        >
                                            {user.status === "ACTIVE" ? "Active" : "Locked"}
                                        </span>
                                    </div>
                                    <div className="text-[13px] leading-[18px] text-[#64748b] whitespace-nowrap">
                                        {formatDate(user.createdAt)}
                                    </div>
                                    <div className="flex items-center justify-end">
                                        <button
                                            type="button"
                                            onClick={() => handleToggleStatus(user)}
                                            disabled={isProtected || isBusy}
                                            className={`inline-flex h-9 items-center justify-center gap-2 rounded-lg px-3 text-[13px] leading-4 font-semibold ${
                                            isProtected
                                                ? "bg-[#f1f5f9] text-[#94a3b8] cursor-not-allowed"
                                                : "border border-[#e2e8f0] bg-white text-[#17223b] hover:bg-slate-50 cursor-pointer"
                                            }`}
                                        >
                                            {user.status === "LOCKED" ? <Unlock size={16} /> : <Lock size={16} />}
                                            {user.status === "LOCKED" ? "Unlock" : "Lock"}
                                        </button>
                                        </div>
                                </div>)
                            })}
                        </div>
                    </div>
                </div>

                <TableFooter
                    page={pageInfo}
                    itemLabel="users"
                    onPageChange={setCurrentPage}
                />
            </div>

            
        </div>
    );
}

export default UserMgr;
import { useEffect, useState } from "react";
import { apiFetch } from "../../services/api";
import type { AdminCourseResponse, Page, PageResponse } from "../../services/interfaces";
import SearchBar from "../../components/SearchBar";
import StatusFilter from "../../components/StatusFilter";
import { Eye, EyeOff } from "lucide-react";
import TableFooter from "../../components/TableFooter";

const gridLayout =
    "grid grid-cols-[minmax(240px,1fr)_136px_142px_100px] items-center gap-6 px-5";

const pillShape =
  "inline-flex items-center rounded-full px-2.5 py-[5px] text-[11px] leading-[13px] font-semibold";

const statusStyle: Record<string, { label: string; classes: string }> = {
  PUBLISHED: { label: "Published", classes: "bg-[#f0fdf4] text-[#15803d]" },
  DRAFT: { label: "Draft", classes: "bg-[#f1f5f9] text-[#64748b]" },
  HIDDEN: { label: "Hidden", classes: "bg-[#fef2f2] text-[#b91c1c]" },
};

const columns = [
    "COURSE",
    "OWNER",
    "STATUS",
    "ACTION",
];

const courseStatusOptions = [
  { label: "Published", value: "PUBLISHED" },
  { label: "Draft", value: "DRAFT" },
  { label: "Hidden", value: "HIDDEN" },
];


const CourseMgr = () => {
    const [courses, setCourses] = useState<AdminCourseResponse[]>([]);
    const [searchQuery, setSearchQuery] = useState("");
    const [submittedQuery, setSubmittedQuery] = useState("");
    const [statusFilter, setStatusFilter] = useState("");
    const [updatingId, setUpdatingId] = useState<string | null>(null);
    const [currentPage, setCurrentPage] = useState(0); // 0-based for backend
    const [pageInfo, setPageInfo] = useState<Page | null>(null);
    
    const handleToggleVisibility = async (course: AdminCourseResponse) => {
    const nextVisibility = course.status === "HIDDEN" ? "PUBLISHED" : "HIDDEN";
    setUpdatingId(course.id);

    try {
        const response = await apiFetch(`/admin/courses/${course.id}/visibility`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ visibility: nextVisibility }),
        });

        if (!response.ok) return;

        const updatedCourse: AdminCourseResponse = await response.json();
        setCourses((prev) =>
        prev.map((c) => (c.id === updatedCourse.id ? updatedCourse : c))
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

        const fetchCourses = async () => {
            try {
                const params = new URLSearchParams();
                if (submittedQuery) {
                    params.set("q", submittedQuery);
                }
                if (statusFilter) {
                    params.set("status", statusFilter);
                }
                params.set("page", String(currentPage));
                params.set("size", "7");
                const queryString = params.toString();
                const endpoint = queryString ? `/admin/courses?${queryString}` : "/admin/courses";
                const response = await apiFetch(endpoint);
                if (!response.ok) return;
                const data: PageResponse<AdminCourseResponse> = await response.json();

                if (isActive) {
                    setCourses(data.content);
                    setPageInfo(data.page);
                }
            } catch {
                // Preserve current view if the request fails
            }
        };

        fetchCourses();

        return () => {
            isActive = false;
        };
    }, [submittedQuery, statusFilter, currentPage]);

    return (
        <div className="space-y-6">
            <p className="text-sm text-muted-foreground">Admin &gt; Courses</p>
            <div>
                <h1 className="text-3xl font-bold">Courses</h1>
                <p className="text-muted-foreground mt-1">
                Hide a course that breaks the rule, or restore it when it is fixed.
                </p>
            </div>

            <div className="flex items-center gap-3">
            <SearchBar
                className="flex-1 min-w-0"
                placeholder="Search by course title"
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
                options={courseStatusOptions}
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
                            {courses.map((course) => {
                                const badge = statusStyle[course.status] ?? {
                                label: course.status,
                                classes: "bg-[#f1f5f9] text-[#64748b]",
                                };
                                const isHidden = course.status === "HIDDEN";
                                const isBusy = updatingId === course.id;

                                return (
                                <div
                                    key={course.id}
                                    className={`${gridLayout} h-16 border-b border-slate-200`}
                                >
                                    {/* COURSE */}
                                    <div className="text-[14px] leading-5 font-semibold text-[#17223b] truncate">
                                    {course.title}
                                    </div>

                                    {/* OWNER */}
                                    <div className="text-[13px] leading-[18px] text-[#17223b] truncate">
                                    {course.ownerName}
                                    </div>

                                    {/* STATUS */}
                                    <div>
                                    <span className={`${pillShape} ${badge.classes}`}>
                                        {badge.label}
                                    </span>
                                    </div>

                                    {/* ACTION */}
                                    <div className="flex items-center justify-end">
                                    <button
                                        type="button"
                                        onClick={() => handleToggleVisibility(course)}
                                        disabled={isBusy}
                                        className={`inline-flex h-9 items-center justify-center gap-2 rounded-lg px-3 text-[13px] leading-4 font-semibold ${
                                        isBusy
                                            ? "bg-[#f1f5f9] text-[#94a3b8] cursor-not-allowed"
                                            : "border border-[#e2e8f0] bg-white text-[#17223b] hover:bg-slate-50 cursor-pointer"
                                        }`}
                                    >
                                        {isHidden ? <Eye size={16} /> : <EyeOff size={16} />}
                                        {isHidden ? "Restore" : "Hide"}
                                    </button>
                                    </div>
                                </div>
                                );
                            })}
                        </div>
                    </div>
                </div>

                <TableFooter
                    page={pageInfo}
                    itemLabel="courses"
                    onPageChange={setCurrentPage}
                />
            </div>

            
        </div>
    );
};

export default CourseMgr
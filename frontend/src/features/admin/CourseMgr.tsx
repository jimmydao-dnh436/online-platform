import { useEffect, useState } from "react";
import { apiFetch } from "../../services/api";
import type { AdminCourseResponse, PageResponse } from "../../services/interfaces";
import SearchCourses from "./components/SearchCourses";

const gridLayout =
    "grid grid-cols-[minmax(240px,1fr)_136px_142px_100px] items-center gap-6 px-5";

const columns = [
    "COURSE",
    "OWNER",
    "STATUS",
    "ACTION",
];

const CourseMgr = () => {
    const [courses, setCourses] = useState<AdminCourseResponse[]>([]);
    const [searchQuery, setSearchQuery] = useState("");
    const [submittedQuery, setSubmittedQuery] = useState("");

    useEffect(() => {
        const timeoutId = window.setTimeout(() => {
            setSubmittedQuery(searchQuery.trim());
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
                const queryString = params.toString();
                const endpoint = queryString ? `/admin/courses?${queryString}` : "/admin/courses";
                const response = await apiFetch(endpoint);
                if (!response.ok) return;
                const data: PageResponse<AdminCourseResponse> = await response.json();

                if (isActive) {
                    setCourses(data.content);
                }
            } catch {
                // Preserve current view if the request fails
            }
        };

        fetchCourses();

        return () => {
            isActive = false;
        };
    }, [submittedQuery]);

    return (
        <div className="space-y-6">
            <p className="text-sm text-muted-foreground">Admin &gt; Courses</p>
            <div>
                <h1 className="text-3xl font-bold">Courses</h1>
                <p className="text-muted-foreground mt-1">
                Hide a course that breaks the rule, or restore it when it is fixed.
                </p>
            </div>

            <SearchCourses
                value={searchQuery}
                onChange={setSearchQuery}
                onSubmit={(value) => setSubmittedQuery(value.trim())}
            />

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
                        {courses.map(course => (
                            <div
                                key={course.id} className={`${gridLayout} h-15 border-b border-slate-200`}>
                                <div>{course.title}</div>
                                <div>{course.ownerName}</div>
                                <div>{course.status}</div>
                                <div>Action</div>
                            </div>
                        ))}
                    </div>
                </div>
            </div>
        </div>
    );
};

export default CourseMgr
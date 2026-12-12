import { useState, useEffect, useCallback } from "react";
import { apiFetch } from "../../services/api";
import { Users, UserPlus, CircleCheck, Activity, Percent, RefreshCw } from "lucide-react";
import type { Figures, CourseFigures, DashboardResponse } from "../../services/interfaces";
import Button from "../../components/Button";

const gridLayout =
    "grid grid-cols-[minmax(240px,1fr)_136px_142px_100px_136px_111px_88px_200px] items-center gap-6 px-5";

const columns = [
    "COURSE",
    "STATUS",
    "ENROLMENTS",
    "ACTIVE",
    "COMPLETED",
    "DROPPED",
    "RATE",
    "AVG. PROGRESS",
];

const Dashboard = () => {
    const [rows, setRows] = useState<CourseFigures[]>([]);
    const [figures, setFigures] = useState<Figures>();
    const [isRefreshing, setIsRefreshing] = useState(false);

    const stats = [
    {
        title: "Total enrolments",
        value: figures?.totalEnrolments.toLocaleString() ?? "0",
        description: "All time",
        icon: Users,
    },
    {
        title: "New enrolments",
        value: figures?.newEnrolmentsLast30Days.toLocaleString() ?? "0",
        description: "Last 30 days",
        icon: UserPlus,
    },
    {
        title: "Completion",
        value: figures?.completionsLast30Days.toLocaleString() ?? "0",
        description: "Last 30 days",
        icon: CircleCheck,
    },
    {
        title: "Active learners",
        value: figures?.activeLearnersLast7Days.toLocaleString() ?? "0",
        description: "Last 7 days",
        icon: Activity,
    },
    {
        title: "Avg. completion rate",
        value: `${((figures?.averageCompletionRate ?? 0)* 100).toFixed(0) }%`,
        description: "Published courses",
        icon: Percent,
    },
    ];

    

    const fetchDashboard = useCallback(async () => {
      setIsRefreshing(true);
      try {
        const response = await apiFetch("/admin/dashboard");
        if (!response.ok) return;
        const data: DashboardResponse = await response.json();
        setRows(data.courses);
        setFigures(data.figures);
      } finally {
        setIsRefreshing(false);
      }
    }, []);

    useEffect(() => {
      fetchDashboard();
    }, [fetchDashboard]);

    return (
          <div className="space-y-6">
      <p className="text-sm text-muted-foreground">
        Admin &gt; Dashboard
      </p>

      <div className="flex items-center justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold">Dashboard</h1>
          <p className="text-muted-foreground mt-1">
            Overview of your learning platform.
          </p>
        </div>

        <Button
          type="button"
          variant="outline"
          onClick={fetchDashboard}
          disabled={isRefreshing}
          className="h-11 shrink-0 cursor-pointer font-semibold text-[13px] leading-4"
        >
          <RefreshCw size={18} className={isRefreshing ? "animate-spin" : ""} />
          Refresh
        </Button>
      </div>

      <div className="grid grid-cols-2 sm:grid-cols-3 xl:grid-cols-5 gap-3">
        {stats.map(({ title, value, description, icon: Icon }) => (
          <div
            key={title}
            className="flex flex-col items-start gap-2.5 flex-1 p-4 rounded-xl border border-slate-200 bg-white"
          >
            <Icon
              size={22}
              className="text-muted-foreground"
            />

            <p className="text-2xl font-bold">
              {value}
            </p>

            <h2 className="text-lg font-semibold">
              {title}
            </h2>

            <p className="text-sm text-muted-foreground">
              {description}
            </p>
          </div>
        ))}
      </div>

      <div className="flex flex-col items-start self-stretch min-w-0 rounded-xl border border-slate-200 bg-white">

        <div className="flex flex-col items-start gap-1 self-stretch px-4 sm:px-6 pt-4 sm:pt-5 pb-4">
          <h2 className="font-semibold text-lg sm:text-xl">
            By course
          </h2>

          <p className="text-xs sm:text-sm text-muted-foreground">
            Sorted by enrolments. Completion rate = completed ÷ all enrolments of the course.
          </p>
        </div>

        <div className="w-full min-w-0 overflow-x-auto">
          <div className="min-w-225">

            {/* Table header */}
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
                {rows.map(row => (
                    <div
                        key={row.courseId} className={`${gridLayout} h-15 border-b border-slate-200`}>
                        <div>{row.title}</div>
                        <div>{row.status}</div>
                        <div>{row.enrolments}</div>
                        <div>{row.active}</div>
                        <div>{row.completed}</div>
                        <div>{row.dropped}</div>
                        <div>{Math.trunc(100*row.completionRate)}%</div>
                        <div>{Math.trunc(row.averageProgressPercent)}%</div>
                    </div>
                ))}
            </div>
          </div>
        </div>
      </div>
    </div>

    );
};

export default Dashboard;
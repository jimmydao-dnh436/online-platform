import { Link, useSearchParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatDate } from "../../lib/format";
import { listMyCourses, type MyCoursesQuery } from "../../services/learningService";
import { isUnreachable, listSavedCourses } from "../../services/offlineLearning";
import { useAuth } from "../../useAuth";
import Thumbnail from "../catalog/Thumbnail";
import ProgressBar from "./ProgressBar";
import SavedCourses from "./SavedCourses";

const PAGE_SIZE = 12; // the server caps size at 50

type Tab = NonNullable<MyCoursesQuery["status"]>;
const TABS: { value: Tab; label: string }[] = [
  { value: "ACTIVE", label: "In progress" },
  { value: "COMPLETED", label: "Completed" },
];

// Tab and page live in the URL so Back and reload keep the learner where they were.
const MyLearning = () => {
  const [params, setParams] = useSearchParams();
  const status: Tab = params.get("status") === "COMPLETED" ? "COMPLETED" : "ACTIVE";
  const parsedPage = Number.parseInt(params.get("page") ?? "", 10);
  const page = Number.isFinite(parsedPage) && parsedPage > 0 ? parsedPage : 0;

  const { user } = useAuth();
  const courses = useAsync(
    (signal) => listMyCourses({ status, page, size: PAGE_SIZE }, signal),
    [status, page],
    { keepPreviousData: true },
  );

  const offline = Boolean(user) && isUnreachable(courses.error);
  const saved = useAsync(
    () => (user && offline ? listSavedCourses(user.id) : Promise.resolve([])),
    [user?.id, offline],
  );

  const selectTab = (tab: Tab) => {
    const next = new URLSearchParams();
    if (tab !== "ACTIVE") next.set("status", tab);
    setParams(next);
  };

  const selectPage = (next: number) => {
    const copy = new URLSearchParams(params);
    if (next > 0) copy.set("page", String(next));
    else copy.delete("page");
    setParams(copy);
  };

  const result = courses.data;

  return (
    <div className="mx-auto w-full max-w-6xl px-4 sm:px-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-3xl font-bold text-gray-900">My learning</h1>
        <Link to="/results" className="font-semibold text-blue-800 underline">My results</Link>
      </div>

      <div role="group" aria-label="Filter by status" className="mt-5 flex gap-2">
        {TABS.map((tab) => (
          <Button
            key={tab.value}
            size="sm"
            variant={tab.value === status ? "primary" : "secondary"}
            aria-pressed={tab.value === status}
            onClick={() => selectTab(tab.value)}
          >
            {tab.label}
          </Button>
        ))}
      </div>

      <div className="mt-6" aria-live="polite" aria-busy={courses.loading}>
        {courses.loading && !result && (
          <div className="flex justify-center py-16">
            <Spinner size={32} label="Loading your courses" />
          </div>
        )}

        {offline && saved.data && <SavedCourses courses={saved.data} onRetry={courses.reload} />}

        {Boolean(courses.error) && !offline && <ErrorMessage error={courses.error} onRetry={courses.reload} />}

        {!courses.error && result && result.content.length === 0 && (
          <EmptyState
            title={status === "ACTIVE" ? "You are not learning anything yet" : "No completed courses yet"}
            description={status === "ACTIVE" ? "Find a course in the catalogue and enrol to start." : "Courses you finish appear here."}
            action={
              <Link
                to="/courses"
                className="inline-flex items-center justify-center rounded-lg bg-blue-700 px-4 py-2 font-medium text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
              >
                Browse courses
              </Link>
            }
          />
        )}

        {!courses.error && result && result.content.length > 0 && (
          <>
            <ul className="grid gap-5 sm:grid-cols-2 lg:grid-cols-3">
              {result.content.map((item) => {
                const title = item.courseTitle ?? "Untitled course";
                return (
                <li
                  key={item.enrolmentId}
                  className="flex flex-col overflow-hidden rounded-xl border border-gray-200 bg-white shadow-sm"
                >
                  <Thumbnail url={item.thumbnailUrl} alt="" className="aspect-video w-full" />
                  <div className="flex flex-1 flex-col gap-3 p-4">
                    <div className="min-w-0">
                      <h2 className="text-lg font-semibold text-gray-900 break-words">
                        {title}
                      </h2>
                      {item.ownerName && (
                        <p className="text-sm text-gray-700 break-words">By {item.ownerName}</p>
                      )}
                    </div>
                    <div>
                      <ProgressBar percent={item.progressPercent} label={`Progress in ${title}`} />
                      <p className="mt-1 text-sm text-gray-700">
                        {item.status === "COMPLETED" ? "Completed" : `${item.progressPercent}% complete`}
                      </p>
                      {item.lastAccessedAt && (
                        <p className="text-sm text-gray-700">Last studied {formatDate(item.lastAccessedAt)}</p>
                      )}
                      {item.lastLessonTitle && (
                        <p className="text-sm text-gray-700 break-words">Last: {item.lastLessonTitle}</p>
                      )}
                    </div>
                    {/* The player asks GET .../resume itself, so one link is enough to continue. */}
                    <Link
                      to={`/learn/${item.courseId}`}
                      aria-label={`${item.status === "COMPLETED" ? "Review" : "Continue"} ${title}`}
                      className="mt-auto inline-flex items-center justify-center rounded-lg bg-blue-700 px-4 py-2 font-medium text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
                    >
                      {item.status === "COMPLETED" ? "Review" : "Continue"}
                    </Link>
                  </div>
                </li>
                );
              })}
            </ul>
            <div className="mt-8">
              <Pagination page={result.page} onChange={selectPage} />
            </div>
          </>
        )}
      </div>
    </div>
  );
};

export default MyLearning;

import { Link, useSearchParams } from "react-router-dom";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { listMyCourses, type MyCoursesQuery } from "../../services/learningService";
import { isUnreachable, listSavedCourses } from "../../services/offlineLearning";
import { useAuth } from "../../useAuth";
import EnrolledCourseCard from "./EnrolledCourseCard";
import RecentResults from "./RecentResults";
import SavedCourses from "./SavedCourses";

const PAGE_SIZE = 12; // the server caps size at 50

type Tab = NonNullable<MyCoursesQuery["status"]>;
const TABS: { value: Tab; label: string }[] = [
  { value: "ACTIVE", label: "In progress" },
  { value: "COMPLETED", label: "Completed" },
];

const BROWSE =
  "inline-flex items-center justify-center rounded-lg bg-blue-700 px-4 py-2 font-medium text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2";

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
      <h1 className="text-3xl font-bold text-gray-900">My learning</h1>

      <nav aria-label="Filter by status" className="mt-4 flex gap-1 overflow-x-auto overflow-y-hidden border-b border-gray-200">
        {TABS.map((tab) => (
          <button
            key={tab.value}
            type="button"
            aria-pressed={tab.value === status}
            onClick={() => selectTab(tab.value)}
            className={`-mb-px whitespace-nowrap border-b-2 px-4 py-2 font-medium focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 ${
              tab.value === status ? "border-blue-700 text-blue-800" : "border-transparent text-gray-700 hover:text-gray-900"
            }`}
          >
            {tab.label}
          </button>
        ))}
      </nav>

      {/* Courses first, side panel second: on a narrow screen the panel moves below the list. */}
      <div className="mt-6 grid gap-6 lg:grid-cols-[minmax(0,1fr)_18rem] lg:items-start">
        <div aria-live="polite" aria-busy={courses.loading}>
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
              action={<Link to="/courses" className={BROWSE}>Browse courses</Link>}
            />
          )}

          {!courses.error && result && result.content.length > 0 && (
            <>
              <ul className="flex flex-col gap-4">
                {result.content.map((item) => (
                  <li key={item.enrolmentId}>
                    <EnrolledCourseCard item={item} />
                  </li>
                ))}
              </ul>
              <div className="mt-8">
                <Pagination page={result.page} onChange={selectPage} />
              </div>
            </>
          )}
        </div>

        {/* Both panels need the server, so they are left out when it cannot be reached. */}
        {!offline && (
          <aside aria-label="Your activity" className="flex flex-col gap-4">
            <RecentResults />
            {result && result.content.length > 0 && (
              <section aria-labelledby="explore-more" className="surface-card p-5">
                <h2 id="explore-more" className="text-lg font-bold text-gray-900">Keep exploring</h2>
                <p className="mt-1 mb-3 text-sm text-gray-700">Find your next course in the catalogue.</p>
                <Link to="/courses" className={BROWSE}>Browse courses</Link>
              </section>
            )}
          </aside>
        )}
      </div>
    </div>
  );
};

export default MyLearning;

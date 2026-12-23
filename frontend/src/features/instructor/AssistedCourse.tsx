import { Link, useParams, useSearchParams } from "react-router-dom";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { findAssistedCourse, type AssistedCourse as Membership } from "../../services/instructorService";
import AnnouncementList from "../community/AnnouncementList";
import AssistedAssessments from "./AssistedAssessments";
import AssistedContent from "./AssistedContent";
import LearnersTab from "./LearnersTab";
import StatusBadge from "./StatusBadge";

const TABS = [
  { key: "content", label: "Content" },
  { key: "announcements", label: "Announcements" },
  { key: "learners", label: "Learners" },
  { key: "assessments", label: "Grading" },
] as const;

type TabKey = (typeof TABS)[number]["key"];

const BACK_LINK = <Link to="/instructor/assisted" className="text-sm text-blue-800 hover:underline">← Courses you assist</Link>;

const View = ({ course }: { course: Membership }) => {
  const [params, setParams] = useSearchParams();
  // The grading tab exists only for an assistant who may grade.
  const tabs = TABS.filter((item) => item.key !== "assessments" || course.canGrade);
  const tab: TabKey = tabs.find((item) => item.key === params.get("tab"))?.key ?? "content";
  const courseId = course.courseId;
  return (
    <div className="mx-auto max-w-5xl px-4">
      {BACK_LINK}
      <div className="mt-2 flex flex-wrap items-center gap-3">
        <h1 className="min-w-0 break-words text-3xl font-bold">{course.title}</h1>
        <StatusBadge status={course.status} />
      </div>
      <p className="mt-2 text-sm text-gray-700">
        You are a teaching assistant. Owner: {course.ownerName ?? "Deleted account"}. Only the owner can change the course
        {course.canGrade ? "; you can grade submissions." : ", and you do not have grading permission."}
      </p>
      <nav aria-label="Course sections" className="mt-6 flex gap-1 overflow-x-auto overflow-y-hidden border-b border-gray-300">
        {tabs.map((item) => (
          <button
            key={item.key}
            type="button"
            aria-current={tab === item.key ? "page" : undefined}
            onClick={() => setParams({ tab: item.key }, { replace: true })}
            className={`-mb-px whitespace-nowrap border-b-2 px-4 py-2 font-medium focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 ${
              tab === item.key ? "border-blue-700 text-blue-800" : "border-transparent text-gray-700 hover:text-gray-900"
            }`}
          >
            {item.label}
          </button>
        ))}
      </nav>
      <div className="mt-6">
        {tab === "content" && <AssistedContent courseId={courseId} />}
        {tab === "announcements" && <AnnouncementList courseId={courseId} emptyText="Announcements posted by the course owner appear here." />}
        {tab === "learners" && <LearnersTab courseId={courseId} />}
        {tab === "assessments" && <AssistedAssessments courseId={courseId} />}
      </div>
    </div>
  );
};

const AssistedCourse = () => {
  const { courseId = "" } = useParams();
  const { data, error, loading, reload } = useAsync((signal) => findAssistedCourse(courseId, signal), [courseId]);
  if (loading && data === undefined) return <div className="mx-auto max-w-5xl px-4"><Spinner label="Loading course" /></div>;
  if (error !== undefined || !data) {
    return (
      <div className="mx-auto max-w-5xl space-y-4 px-4">
        {BACK_LINK}
        {error !== undefined ? <ErrorMessage error={error} onRetry={reload} /> : (
          <p role="alert" className="rounded-lg border border-amber-300 bg-amber-50 p-4 text-amber-900">You are not a teaching assistant of this course.</p>
        )}
      </div>
    );
  }
  return <View key={courseId} course={data} />;
};

export default AssistedCourse;

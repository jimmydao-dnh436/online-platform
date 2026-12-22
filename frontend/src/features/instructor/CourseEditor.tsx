import { useState, type KeyboardEvent } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import CourseAnnouncementsTab from "../community/CourseAnnouncementsTab";
import CourseRemindersTab from "../community/CourseRemindersTab";
import { getCourse, listLearners, type Course } from "../../services/instructorService";
import ContentTab from "./ContentTab";
import DetailsTab from "./DetailsTab";
import { isForbidden } from "./helpers";
import LearnersTab from "./LearnersTab";
import StatusBadge from "./StatusBadge";
import TeamTab from "./TeamTab";

const TABS = [
  { key: "details", label: "Details" },
  { key: "content", label: "Content" },
  { key: "team", label: "Team" },
  { key: "learners", label: "Learners" },
  { key: "announcements", label: "Announcements" },
  { key: "reminders", label: "Reminders" },
] as const;

type TabKey = (typeof TABS)[number]["key"];

const isTabKey = (value: string | null): value is TabKey =>
  TABS.some((tab) => tab.key === value);

const BACK_LINK = (
  <Link
    to="/instructor"
    className="text-sm text-blue-800 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600"
  >
    Back to my courses
  </Link>
);

// Reading the learners is allowed to the course team only, so it tells a teaching assistant from anybody else.
const NotOwnerView = ({ courseId }: { courseId: string }) => {
  const team = useAsync((signal) => listLearners(courseId, { page: 0, size: 1 }, signal), [courseId]);
  return (
    <div className="mx-auto max-w-5xl px-4">
      {BACK_LINK}
      <h1 className="mt-2 text-3xl font-bold">Course</h1>
      {team.loading && <Spinner />}
      {!team.loading && !team.data && (
        <p role="alert" className="mt-4 rounded-lg border border-amber-300 bg-amber-50 p-4 text-amber-900">
          You do not have access to this course. Only its owner and teaching assistants can open it here.
        </p>
      )}
      {team.data && (
        <>
          <p role="status" className="mt-4 rounded-lg border border-amber-300 bg-amber-50 p-4 text-amber-900">
            Only the course owner can edit this course. As a teaching assistant you can view the learners below.
          </p>
          <Link to={`/courses/${courseId}/announcements`} className="mt-3 inline-block text-blue-800 underline">Read course announcements</Link>
          <h2 className="mt-6 text-xl font-semibold">Learners</h2>
          <div className="mt-3">
            <LearnersTab courseId={courseId} />
          </div>
        </>
      )}
    </div>
  );
};

const CourseEditor = () => {
  const { id = "" } = useParams();
  const [searchParams, setSearchParams] = useSearchParams();
  const requested = searchParams.get("tab");
  const tab: TabKey = isTabKey(requested) ? requested : "details";

  const { data, error, loading, reload } = useAsync((signal) => getCourse(id, signal), [id]);
  // A successful write returns the course with its new version. It is kept here so every tab and
  // the next write use the latest version instead of the one from the first load.
  const [saved, setSaved] = useState<Course | null>(null);
  const course = saved && saved.id === id ? saved : data;

  const reloadCourse = () => {
    // Drop the local copy first, otherwise it would keep masking the fresh server state.
    setSaved(null);
    reload();
  };

  const selectTab = (key: TabKey) => setSearchParams({ tab: key }, { replace: true });

  const onTabKeyDown = (event: KeyboardEvent, index: number) => {
    const step = event.key === "ArrowRight" ? 1 : event.key === "ArrowLeft" ? -1 : 0;
    if (step === 0) return;
    event.preventDefault();
    const next = TABS[(index + step + TABS.length) % TABS.length];
    selectTab(next.key);
    document.getElementById(`tab-${next.key}`)?.focus();
  };

  if (!course && loading) {
    return (
      <div className="mx-auto max-w-5xl px-4">
        <Spinner />
      </div>
    );
  }

  // A teaching assistant cannot open the editor (the course read needs the owner permission) but may
  // still read the learners, so that section stays available instead of a dead end.
  if (!course && isForbidden(error)) return <NotOwnerView courseId={id} />;

  if (!course) {
    return (
      <div className="mx-auto max-w-5xl px-4">
        {BACK_LINK}
        <div className="mt-4">
          <ErrorMessage error={error} onRetry={reloadCourse} />
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-5xl px-4">
      {BACK_LINK}
      <div className="mt-2 flex flex-wrap items-center gap-3">
        <h1 className="min-w-0 break-words text-3xl font-bold">{course.title}</h1>
        <StatusBadge status={course.status} />
      </div>
      <Link to={`/instructor/courses/${course.id}/assessments`} className="mt-4 inline-flex rounded-lg bg-white px-4 py-2 font-medium text-blue-800 shadow-sm ring-1 ring-slate-200 hover:bg-blue-50 focus-visible:outline-2 focus-visible:outline-blue-700">Manage assessments →</Link>

      <div
        role="tablist"
        aria-label="Course sections"
        className="mt-6 flex gap-1 overflow-x-auto border-b border-gray-300"
      >
        {TABS.map((item, index) => (
          <button
            key={item.key}
            type="button"
            role="tab"
            id={`tab-${item.key}`}
            aria-selected={tab === item.key}
            aria-controls="editor-panel"
            tabIndex={tab === item.key ? 0 : -1}
            onClick={() => selectTab(item.key)}
            onKeyDown={(event) => onTabKeyDown(event, index)}
            className={`-mb-px whitespace-nowrap border-b-2 px-4 py-2 font-medium focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 ${
              tab === item.key
                ? "border-blue-700 text-blue-800"
                : "border-transparent text-gray-700 hover:text-gray-900"
            }`}
          >
            {item.label}
          </button>
        ))}
      </div>

      <div
        role="tabpanel"
        id="editor-panel"
        aria-labelledby={`tab-${tab}`}
        className="mt-6"
      >
        {tab === "details" && (
          <DetailsTab
            course={course}
            reloading={loading}
            onChange={setSaved}
            onReload={reloadCourse}
          />
        )}
        {tab === "content" && <ContentTab courseId={course.id} status={course.status} />}
        {tab === "team" && <TeamTab courseId={course.id} />}
        {tab === "learners" && <LearnersTab courseId={course.id} />}
        {tab === "announcements" && <CourseAnnouncementsTab courseId={course.id} hidden={course.status === "HIDDEN"} />}
        {tab === "reminders" && <CourseRemindersTab courseId={course.id} hidden={course.status === "HIDDEN"} />}
      </div>
    </div>
  );
};

export default CourseEditor;

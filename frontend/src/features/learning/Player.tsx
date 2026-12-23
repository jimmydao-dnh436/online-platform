import { ChevronDown } from "lucide-react";
import { useEffect, useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { plural } from "../../lib/format";
import {
  getOutline,
  getResume,
  learningErrorMessage,
  type LessonState,
  type Progress,
} from "../../services/learningService";
import { ApiError } from "../../services/errors";
import { cachedOutline, cachedResume, downloadCourse, onOfflineChange, type SavedOutline } from "../../services/offlineLearning";
import { useAuth } from "../../useAuth";
import LessonDiscussion from "../community/LessonDiscussion";
import LessonPane from "./LessonPane";
import OutlineSidebar from "./OutlineSidebar";
import ProgressBar from "./ProgressBar";

const HEADER_LINK = "rounded text-sm font-semibold text-blue-800 hover:underline focus-visible:outline-2 focus-visible:outline-blue-700";

// The route has no lesson segment, so the open lesson lives in `?lesson=<id>`. Without it the
// player asks GET .../resume where to continue.
const Player = () => {
  const { user } = useAuth();
  const { courseId = "" } = useParams();
  const [params, setParams] = useSearchParams();
  const lessonParam = params.get("lesson");
  const [live, setLive] = useState<Progress | null>(null);
  const [downloadState, setDownloadState] = useState("");
  // On small screens the outline is a panel above the lesson. It remembers which lesson it was opened on, so
  // choosing another lesson closes it without an effect.
  const [outlineOpenFor, setOutlineOpenFor] = useState<string | null>(null);

  const outline = useAsync<SavedOutline>((signal) => user ? cachedOutline(user.id, courseId, signal) : getOutline(courseId, signal), [courseId, user?.id]);
  const resume = useAsync(
    (signal) => (lessonParam ? Promise.resolve(null) : user ? cachedResume(user.id, courseId, signal) : getResume(courseId, signal)),
    [courseId, lessonParam, user?.id],
  );

  // The saved progress is stale once something is queued or synced, so show the outline's own again.
  const { reload: reloadOutline } = outline;
  const refreshProgress = () => {
    setLive(null);
    reloadOutline();
  };
  useEffect(() => onOfflineChange(() => { setLive(null); reloadOutline(); }), [reloadOutline]);

  if (outline.error) {
    const refused = outline.error instanceof ApiError && outline.error.status === 403;
    return (
      <div className="mx-auto w-full max-w-3xl px-4 sm:px-6">
        <ErrorMessage error={outline.error} message={learningErrorMessage(outline.error)} onRetry={refused ? undefined : outline.reload} />
        <div className="mt-4 flex gap-4">
          <Link to="/learn" className="text-blue-700 underline">Back to my learning</Link>
          <Link to="/courses" className="text-blue-700 underline">Browse courses</Link>
        </div>
      </div>
    );
  }
  if (!outline.data) {
    return (
      <div className="flex justify-center py-24">
        <Spinner size={32} label="Loading course" />
      </div>
    );
  }

  const data = outline.data;
  const lessons = data.chapters.flatMap((chapter) => chapter.lessons);
  const states = new Map<string, LessonState>(lessons.map((l) => [l.lessonId, l.state]));
  // If resume fails (e.g. a course without lessons), fall back to the first unlocked lesson.
  const fallback = resume.error ? lessons.find((l) => l.state !== "LOCKED")?.lessonId : undefined;
  const activeId = lessonParam ?? resume.data?.lessonId ?? fallback;
  const progress = live && live.courseId === courseId ? live : data.progress;

  const pending = new Set(data.pendingLessonIds);
  const navigate = (lessonId: string) => setParams({ lesson: lessonId });
  const outlineOpen = activeId !== undefined && outlineOpenFor === activeId;

  return (
    <div className="mx-auto w-full max-w-6xl px-4 sm:px-6">
      <nav aria-label="Breadcrumb" className="text-sm text-gray-700">
        <Link to="/learn" className="underline">My learning</Link>
      </nav>
      <h1 className="mt-2 text-2xl font-bold text-gray-900 break-words">{data.courseTitle}</h1>
      {/* One compact row, all secondary: the lesson below carries the only primary button of the page. */}
      <div className="mt-2 flex flex-wrap items-center gap-x-6 gap-y-2">
        <div className="flex w-full items-center gap-3 sm:w-80">
          <ProgressBar percent={progress.percent} label={`Progress in ${data.courseTitle}`} />
          <p className="shrink-0 text-sm text-gray-700" aria-live="polite">
            {progress.completedLessons} of {plural(progress.totalLessons, "lesson")} · {progress.percent}%
            {pending.size > 0 && ` · ${pending.size} waiting to sync`}
          </p>
        </div>
        <Link to={`/learn/${courseId}/assessments`} className={HEADER_LINK}>Assessments</Link>
        <Link to={`/courses/${courseId}/announcements`} className={HEADER_LINK}>Announcements</Link>
        {user && <button type="button" className={HEADER_LINK} onClick={() => { setDownloadState("Saving reading lessons…"); void downloadCourse(user.id, courseId).then((count) => setDownloadState(`${plural(count, "reading lesson")} available offline on this device. Video and external files need a connection.`)).catch(() => setDownloadState("Could not save every reading lesson. Check your connection and try again.")); }}>Save reading lessons offline</button>}
      </div>
      {downloadState && <p role="status" className="mt-2 text-sm text-slate-700">{downloadState}</p>}

      <div className="mt-6 grid gap-8 lg:grid-cols-[minmax(0,1fr)_20rem]">
        <section aria-label="Lesson" className="min-w-0" aria-busy={resume.loading}>
          {lessons.length === 0 ? (
            <EmptyState title="No lessons yet" description="The instructor has not added any lessons." />
          ) : activeId ? (
            <LessonPane
              key={activeId}
              courseId={courseId}
              lessonId={activeId}
              stateOf={(id) => states.get(id)}
              onNavigate={navigate}
              onProgress={(next, reloadOutline) => {
                setLive(next);
                if (reloadOutline) outline.reload();
              }}
              pendingSync={pending.has(activeId)}
              onQueued={refreshProgress}
            />
          ) : (
            <Spinner size={28} label="Finding where you left off" />
          )}
          {activeId && lessons.length > 0 && (
            <div className="mt-10 border-t border-gray-200 pt-6">
              <LessonDiscussion key={activeId} courseId={courseId} lessonId={activeId} />
            </div>
          )}
        </section>
        <aside className="order-first min-w-0 lg:order-none">
          <button
            type="button"
            aria-expanded={outlineOpen}
            aria-controls="course-outline"
            onClick={() => setOutlineOpenFor(outlineOpen ? null : (activeId ?? null))}
            className="flex w-full items-center justify-between gap-2 rounded-lg border border-gray-200 bg-white px-4 py-3 font-semibold text-gray-900 focus-visible:outline-2 focus-visible:outline-blue-700 lg:hidden"
          >
            Course content
            <ChevronDown size={18} aria-hidden="true" className={`transition-transform ${outlineOpen ? "rotate-180" : ""}`} />
          </button>
          <div id="course-outline" className={`${outlineOpen ? "mt-3" : "hidden"} lg:mt-0 lg:block`}>
            <OutlineSidebar outline={data} activeLessonId={activeId} />
          </div>
        </aside>
      </div>
    </div>
  );
};

export default Player;

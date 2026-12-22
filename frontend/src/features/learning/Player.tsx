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

// The route has no lesson segment, so the open lesson lives in `?lesson=<id>`. Without it the
// player asks GET .../resume where to continue.
const Player = () => {
  const { user } = useAuth();
  const { courseId = "" } = useParams();
  const [params, setParams] = useSearchParams();
  const lessonParam = params.get("lesson");
  const [live, setLive] = useState<Progress | null>(null);
  const [downloadState, setDownloadState] = useState("");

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

  return (
    <div className="mx-auto w-full max-w-6xl px-4 sm:px-6">
      <nav aria-label="Breadcrumb" className="text-sm text-gray-700">
        <Link to="/learn" className="underline">My learning</Link>
      </nav>
      <h1 className="mt-2 text-2xl font-bold text-gray-900 break-words">{data.courseTitle}</h1>
      <Link to={`/learn/${courseId}/assessments`} className="mt-3 inline-flex rounded-lg bg-white px-4 py-2 font-medium text-blue-800 shadow-sm ring-1 ring-slate-200 hover:bg-blue-50 focus-visible:outline-2 focus-visible:outline-blue-700">View assessments →</Link>
      <Link to={`/courses/${courseId}/announcements`} className="ml-3 mt-3 inline-flex rounded-lg bg-white px-4 py-2 font-medium text-blue-800 shadow-sm ring-1 ring-slate-200 hover:bg-blue-50 focus-visible:outline-2 focus-visible:outline-blue-700">Announcements</Link>
      {user && <button type="button" className="ml-3 mt-3 rounded-lg bg-blue-700 px-4 py-2 font-medium text-white hover:bg-blue-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-blue-700" onClick={() => { setDownloadState("Saving reading lessons…"); void downloadCourse(user.id, courseId).then((count) => setDownloadState(`${plural(count, "reading lesson")} available offline on this device. Video and external files need a connection.`)).catch(() => setDownloadState("Could not save every reading lesson. Check your connection and try again.")); }}>Save reading lessons offline</button>}
      {downloadState && <p role="status" className="mt-2 text-sm text-slate-700">{downloadState}</p>}
      <div className="mt-3 max-w-md">
        <ProgressBar percent={progress.percent} label={`Progress in ${data.courseTitle}`} />
        <p className="mt-1 text-sm text-gray-700" aria-live="polite">
          {progress.completedLessons} of {plural(progress.totalLessons, "lesson")} · {progress.percent}%
          {pending.size > 0 && ` · ${pending.size} waiting to sync`}
        </p>
      </div>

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
        <aside className="min-w-0">
          <OutlineSidebar outline={data} activeLessonId={activeId} />
        </aside>
      </div>
    </div>
  );
};

export default Player;

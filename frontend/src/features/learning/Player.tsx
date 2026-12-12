import { useState } from "react";
import { Link, useParams, useSearchParams } from "react-router-dom";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import {
  getOutline,
  getResume,
  learningErrorMessage,
  type LessonState,
  type Progress,
} from "../../services/learningService";
import { ApiError } from "../../services/errors";
import LessonPane from "./LessonPane";
import OutlineSidebar from "./OutlineSidebar";
import ProgressBar from "./ProgressBar";

// The route has no lesson segment, so the open lesson lives in `?lesson=<id>`. Without it the
// player asks GET .../resume where to continue.
const Player = () => {
  const { courseId = "" } = useParams();
  const [params, setParams] = useSearchParams();
  const lessonParam = params.get("lesson");
  const [live, setLive] = useState<Progress | null>(null);

  const outline = useAsync((signal) => getOutline(courseId, signal), [courseId]);
  const resume = useAsync(
    (signal) => (lessonParam ? Promise.resolve(null) : getResume(courseId, signal)),
    [courseId, lessonParam],
  );

  if (outline.error) {
    const refused = outline.error instanceof ApiError && outline.error.status === 403;
    return (
      <div className="mx-auto w-full max-w-3xl px-4 sm:px-6">
        <ErrorMessage error={outline.error} onRetry={refused ? undefined : outline.reload} />
        <p className="mt-3 text-sm text-gray-800">{learningErrorMessage(outline.error)}</p>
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

  const navigate = (lessonId: string) => setParams({ lesson: lessonId });

  return (
    <div className="mx-auto w-full max-w-6xl px-4 sm:px-6">
      <nav aria-label="Breadcrumb" className="text-sm text-gray-700">
        <Link to="/learn" className="underline">My learning</Link>
      </nav>
      <h1 className="mt-2 text-2xl font-bold text-gray-900 break-words">{data.courseTitle}</h1>
      <div className="mt-3 max-w-md">
        <ProgressBar percent={progress.percent} label={`Progress in ${data.courseTitle}`} />
        <p className="mt-1 text-sm text-gray-700" aria-live="polite">
          {progress.completedLessons} of {progress.totalLessons} lessons · {progress.percent}%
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
            />
          ) : (
            <Spinner size={28} label="Finding where you left off" />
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

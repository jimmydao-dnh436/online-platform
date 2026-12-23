import { CheckCircle2, Circle, CircleDot, Lock } from "lucide-react";
import { Link } from "react-router-dom";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatDuration, plural } from "../../lib/format";
import { getOutline, type CourseOutline, type LessonState } from "../../services/learningService";
import { CONTENT_TYPE_LABELS } from "../catalog/format";

// Icon and wording per state; the wording is read by screen readers, so colour is never the only cue.
const STATES: Record<LessonState, { label: string; Icon: typeof Circle; color: string }> = {
  COMPLETED: { label: "Completed", Icon: CheckCircle2, color: "text-emerald-700" },
  IN_PROGRESS: { label: "In progress", Icon: CircleDot, color: "text-blue-700" },
  NOT_STARTED: { label: "Not started", Icon: Circle, color: "text-gray-500" },
  LOCKED: { label: "Locked", Icon: Lock, color: "text-gray-500" },
};

/** The chapter to unfold first: where work is left, preferring the one the learner was last in. */
const currentChapterId = (outline: CourseOutline, lastLessonId: string | null) => {
  const unfinished = outline.chapters.filter((chapter) => chapter.completedLessons < chapter.totalLessons);
  const last = unfinished.find((chapter) => chapter.lessons.some((lesson) => lesson.lessonId === lastLessonId));
  return (last ?? unfinished[0])?.chapterId;
};

interface CourseOutlinePreviewProps {
  courseId: string;
  lastLessonId: string | null;
}

// Mounted only while a course card is expanded, so the list costs one request until the learner asks for more.
const CourseOutlinePreview = ({ courseId, lastLessonId }: CourseOutlinePreviewProps) => {
  const outline = useAsync((signal) => getOutline(courseId, signal), [courseId]);

  if (outline.error !== undefined) return <ErrorMessage error={outline.error} onRetry={outline.reload} />;
  if (!outline.data) return <Spinner label="Loading course outline" />;

  const { chapters, progress } = outline.data;
  if (chapters.length === 0) return <p className="text-sm text-gray-700">This course has no lessons yet.</p>;
  const current = currentChapterId(outline.data, lastLessonId);

  return (
    <div className="space-y-2">
      <p className="text-sm text-gray-700">
        {progress.completedLessons} of {plural(progress.totalLessons, "lesson")} completed
      </p>
      {chapters.map((chapter) => (
        // <details> gives keyboard support and the open/closed state without extra code.
        <details key={chapter.chapterId} open={chapter.chapterId === current} className="rounded-lg border border-gray-200">
          <summary className="cursor-pointer rounded-lg px-3 py-2 text-sm font-semibold text-gray-900 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600">
            {chapter.title}{" "}
            <span className="font-normal text-gray-700">
              ({chapter.completedLessons}/{chapter.totalLessons})
            </span>
          </summary>
          <ol className="border-t border-gray-200 px-1 py-1">
            {chapter.lessons.map((lesson) => {
              const { label, Icon, color } = STATES[lesson.state];
              const meta = [CONTENT_TYPE_LABELS[lesson.type] ?? lesson.type, formatDuration(lesson.durationSeconds)]
                .filter(Boolean)
                .join(" · ");
              const body = (
                <>
                  <Icon size={18} aria-hidden="true" className={`mt-0.5 shrink-0 ${color}`} />
                  <span className="min-w-0">
                    <span className="block break-words">{lesson.title}</span>
                    <span className="block text-xs text-gray-700">{meta} · {label}</span>
                  </span>
                </>
              );
              const row = "flex gap-2 rounded-md px-2 py-1.5 text-sm";
              return (
                <li key={lesson.lessonId}>
                  {lesson.state === "LOCKED" ? (
                    // Not a link: the server refuses to open a locked lesson.
                    <span aria-disabled="true" className={`${row} text-gray-600`}>{body}</span>
                  ) : (
                    <Link
                      to={`/learn/${courseId}?lesson=${encodeURIComponent(lesson.lessonId)}`}
                      className={`${row} text-gray-900 hover:bg-gray-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600`}
                    >
                      {body}
                    </Link>
                  )}
                </li>
              );
            })}
          </ol>
        </details>
      ))}
    </div>
  );
};

export default CourseOutlinePreview;

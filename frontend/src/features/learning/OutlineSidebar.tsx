import { Link } from "react-router-dom";
import type { LessonState } from "../../services/learningService";
import type { SavedOutline } from "../../services/offlineLearning";
import { CONTENT_TYPE_LABELS, formatDuration } from "../catalog/format";

const STATE_LABELS: Record<LessonState, string> = {
  COMPLETED: "Completed",
  IN_PROGRESS: "In progress",
  NOT_STARTED: "Not started",
  LOCKED: "Locked",
};

interface OutlineSidebarProps {
  outline: SavedOutline;
  activeLessonId: string | undefined;
}

const OutlineSidebar = ({ outline, activeLessonId }: OutlineSidebarProps) => (
  <nav aria-label="Course outline">
    <h2 className="text-lg font-semibold text-gray-900 max-lg:sr-only">Course content</h2>
    <ol className="mt-3 flex flex-col gap-4">
      {outline.chapters.map((chapter) => (
        <li key={chapter.chapterId}>
          <h3 className="text-sm font-semibold text-gray-900 break-words">
            {chapter.title}{" "}
            <span className="font-normal text-gray-700">
              ({chapter.completedLessons}/{chapter.totalLessons})
            </span>
          </h3>
          <ol className="mt-1 flex flex-col">
            {chapter.lessons.map((lesson) => {
              const active = lesson.lessonId === activeLessonId;
              const meta = [
                CONTENT_TYPE_LABELS[lesson.type] ?? lesson.type,
                formatDuration(lesson.durationSeconds),
                STATE_LABELS[lesson.state],
                outline.pendingLessonIds?.includes(lesson.lessonId) ? "waiting to sync" : null,
              ]
                .filter(Boolean)
                .join(" · ");
              const body = (
                <>
                  <span className="block break-words">{lesson.title}</span>
                  <span className="block text-xs text-gray-700">{meta}</span>
                </>
              );
              const base = "block rounded-md px-2 py-1.5 text-sm";
              return (
                <li key={lesson.lessonId}>
                  {lesson.state === "LOCKED" ? (
                    // Not a link: opening a locked lesson is refused by the server (LESSON_LOCKED).
                    <span aria-disabled="true" className={`${base} text-gray-600`}>
                      {body}
                    </span>
                  ) : (
                    <Link
                      to={`?lesson=${encodeURIComponent(lesson.lessonId)}`}
                      aria-current={active ? "true" : undefined}
                      className={`${base} focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 ${
                        active ? "bg-blue-100 font-semibold text-blue-900" : "text-gray-900 hover:bg-gray-100"
                      }`}
                    >
                      {body}
                    </Link>
                  )}
                </li>
              );
            })}
          </ol>
        </li>
      ))}
    </ol>
  </nav>
);

export default OutlineSidebar;

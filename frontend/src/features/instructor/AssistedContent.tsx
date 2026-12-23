import { useState } from "react";
import { Link } from "react-router-dom";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { CONTENT_TYPE_LABELS, labelFor } from "../../lib/labels";
import { listSections, type Lesson } from "../../services/instructorService";
import LessonMaterial, { type VideoHandlers } from "../learning/LessonMaterial";
import { formatDuration } from "./helpers";

// Watching as an assistant records no progress.
const NO_PROGRESS: VideoHandlers = { startAtSeconds: 0, onTime: () => undefined, onPause: () => undefined, onEnded: () => undefined };

const LessonItem = ({ courseId, lesson }: { courseId: string; lesson: Lesson }) => {
  // The material is mounted only once asked for, so a long course loads no videos up front.
  const [open, setOpen] = useState(false);
  const duration = formatDuration(lesson.durationSeconds);
  return (
    <li className="space-y-2 py-3">
      <h3 className="break-words font-medium text-gray-900">{lesson.title}</h3>
      <p className="text-sm text-gray-600">{labelFor(CONTENT_TYPE_LABELS, lesson.contentType)}{duration && ` · ${duration}`}</p>
      {lesson.description && <p className="whitespace-pre-wrap break-words text-sm text-gray-700">{lesson.description}</p>}
      <div className="flex flex-wrap gap-4 text-sm">
        <button type="button" className="font-semibold text-blue-800 underline" aria-expanded={open} aria-label={`${open ? "Hide" : "Show"} material of ${lesson.title}`} onClick={() => setOpen(!open)}>
          {open ? "Hide material" : "Show material"}
        </button>
        <Link to={`/courses/${courseId}/lessons/${lesson.id}/discussion`} className="font-semibold text-blue-800 underline" aria-label={`Discussion of lesson ${lesson.title}`}>Discussion</Link>
      </div>
      {open && <LessonMaterial type={lesson.contentType} title={lesson.title} contentUrl={lesson.contentUrl} text={lesson.content} video={NO_PROGRESS} />}
    </li>
  );
};

/** Modules and lessons of a course, read-only. */
const AssistedContent = ({ courseId }: { courseId: string }) => {
  const { data, error, loading, reload } = useAsync((signal) => listSections(courseId, signal), [courseId]);
  if (loading && !data) return <Spinner label="Loading content" />;
  if (error !== undefined || !data) return <ErrorMessage error={error} onRetry={reload} />;
  if (data.length === 0) return <EmptyState title="No modules yet" description="The course owner has not added any content." />;
  return (
    <ol className="space-y-4">
      {data.map((section) => (
        <li key={section.id} className="rounded-xl border border-gray-200 bg-white p-5">
          <h2 className="break-words text-lg font-semibold">{section.title}</h2>
          {section.description && <p className="mt-1 break-words text-sm text-gray-700">{section.description}</p>}
          {section.lessons.length === 0 ? (
            <p className="mt-2 text-sm text-gray-600">No lessons in this module.</p>
          ) : (
            <ul className="mt-2 divide-y divide-gray-100">
              {section.lessons.map((lesson) => <LessonItem key={lesson.id} courseId={courseId} lesson={lesson} />)}
            </ul>
          )}
        </li>
      ))}
    </ol>
  );
};

export default AssistedContent;

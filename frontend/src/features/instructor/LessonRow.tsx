import { useState } from "react";
import { Link } from "react-router-dom";
import Button from "../../components/ui/Button";
import {
  deleteLesson,
  updateLesson,
  type Lesson,
} from "../../services/instructorService";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import { safeHttpUrl } from "../../lib/safeUrl";
import { CONTENT_TYPE_LABELS, labelFor } from "../../lib/labels";
import { formatDuration } from "./helpers";
import LessonForm, { type LessonValues } from "./LessonForm";

export type Perform = (work: () => Promise<unknown>, success: string) => Promise<void>;

interface LessonRowProps {
  courseId: string;
  sectionId: string;
  lesson: Lesson;
  index: number;
  count: number;
  locked: boolean;
  busy: boolean;
  perform: Perform;
  onMove: (delta: -1 | 1) => void;
}

const LessonRow = ({ courseId, sectionId, lesson, index, count, locked, busy, perform, onMove }: LessonRowProps) => {
  const [editing, setEditing] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const link = safeHttpUrl(lesson.contentUrl);

  const save = (v: LessonValues) =>
    // contentType is deliberately not sent: the backend does not allow changing it.
    perform(async () => {
      await updateLesson(courseId, sectionId, lesson.id, {
        title: v.title.trim(),
        description: v.description,
        contentUrl: v.contentType === "TEXT" ? undefined : v.contentUrl.trim(),
        content: v.contentType === "TEXT" ? v.content : undefined,
        durationSeconds: v.contentType === "VIDEO" ? Number(v.durationSeconds) : undefined,
      });
      setEditing(false);
    }, "Lesson saved.");

  if (editing) {
    return <li><LessonForm lesson={lesson} busy={busy} onSubmit={(v) => void save(v)} onCancel={() => setEditing(false)} /></li>;
  }

  return (
    <li className="flex flex-col gap-2 rounded-lg border border-gray-200 bg-white p-3 sm:flex-row sm:items-center sm:justify-between">
      <div className="min-w-0">
        <p className="break-words font-medium">{lesson.title}</p>
        <p className="text-xs text-gray-600">
          {labelFor(CONTENT_TYPE_LABELS, lesson.contentType)}
          {lesson.contentType === "VIDEO" && formatDuration(lesson.durationSeconds) ? ` - ${formatDuration(lesson.durationSeconds)}` : ""}
          {link && (<> - <a href={link} target="_blank" rel="noopener noreferrer" className="text-blue-800 underline">Open material</a></>)}
          {" - "}<Link to={`/courses/${courseId}/lessons/${lesson.id}/discussion`} className="text-blue-800 underline" aria-label={`Discussion of lesson ${lesson.title}`}>Discussion</Link>
        </p>
      </div>
      {!locked && (
        <div className="flex flex-wrap gap-2">
          <Button size="sm" variant="ghost" disabled={busy || index === 0} onClick={() => onMove(-1)} aria-label={`Move lesson ${lesson.title} up`}>Move up</Button>
          <Button size="sm" variant="ghost" disabled={busy || index === count - 1} onClick={() => onMove(1)} aria-label={`Move lesson ${lesson.title} down`}>Move down</Button>
          <Button size="sm" variant="secondary" disabled={busy} onClick={() => setEditing(true)} aria-label={`Edit lesson ${lesson.title}`}>Edit</Button>
          <Button size="sm" variant="danger" disabled={busy} onClick={() => setConfirming(true)} aria-label={`Delete lesson ${lesson.title}`}>Delete</Button>
        </div>
      )}
      {confirming && (
        <ConfirmDialog open danger title="Delete this lesson?" confirmLabel="Delete lesson" busy={busy}
          onConfirm={() => void perform(() => deleteLesson(courseId, sectionId, lesson.id), "Lesson deleted.").then(() => setConfirming(false))}
          onCancel={() => setConfirming(false)}>
          "{lesson.title}" will be removed from the course.
        </ConfirmDialog>
      )}
    </li>
  );
};

export default LessonRow;

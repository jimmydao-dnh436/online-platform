import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import {
  createLesson,
  deleteSection,
  reorderLessons,
  updateSection,
  type Section,
} from "../../services/instructorService";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import FormField from "./FormField";
import { INPUT_CLASS, moveItem } from "./helpers";
import LessonForm from "./LessonForm";
import LessonRow, { type Perform } from "./LessonRow";

interface SectionItemProps {
  courseId: string;
  section: Section;
  index: number;
  count: number;
  locked: boolean;
  busy: boolean;
  perform: Perform;
  onMove: (delta: -1 | 1) => void;
}

const SectionItem = ({ courseId, section, index, count, locked, busy, perform, onMove }: SectionItemProps) => {
  const [editing, setEditing] = useState(false);
  const [title, setTitle] = useState(section.title);
  const [titleError, setTitleError] = useState<string | undefined>();
  const [addingLesson, setAddingLesson] = useState(false);
  const [confirming, setConfirming] = useState(false);
  const hasLessons = section.lessons.length > 0;

  const saveTitle = (event: FormEvent) => {
    event.preventDefault();
    if (!title.trim()) return setTitleError("Title is required");
    setTitleError(undefined);
    void perform(async () => {
      await updateSection(courseId, section.id, { title: title.trim() });
      setEditing(false);
    }, "Chapter saved.");
  };

  const moveLesson = (from: number, delta: -1 | 1) => {
    const ids = moveItem(section.lessons.map((l) => l.id), from, delta);
    void perform(() => reorderLessons(courseId, section.id, ids), "Lesson order saved.");
  };

  return (
    <li className="rounded-xl border border-gray-200 bg-white p-4">
      {editing ? (
        <form onSubmit={saveTitle} noValidate className="space-y-2">
          <FormField id={`section-${section.id}`} label="Chapter title" required error={titleError}>
            <input id={`section-${section.id}`} className={INPUT_CLASS} value={title} maxLength={200} disabled={busy}
              aria-describedby={`section-${section.id}-msg`} onChange={(e) => setTitle(e.target.value)} />
          </FormField>
          <div className="flex gap-2">
            <Button type="submit" size="sm" loading={busy}>Save chapter</Button>
            <Button variant="secondary" size="sm" disabled={busy} onClick={() => { setEditing(false); setTitle(section.title); }}>Cancel</Button>
          </div>
        </form>
      ) : (
        <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
          <h3 className="min-w-0 break-words text-lg font-semibold">{index + 1}. {section.title}</h3>
          {!locked && (
            <div className="flex flex-wrap gap-2">
              <Button size="sm" variant="ghost" disabled={busy || index === 0} onClick={() => onMove(-1)} aria-label={`Move chapter ${section.title} up`}>Move up</Button>
              <Button size="sm" variant="ghost" disabled={busy || index === count - 1} onClick={() => onMove(1)} aria-label={`Move chapter ${section.title} down`}>Move down</Button>
              <Button size="sm" variant="secondary" disabled={busy} onClick={() => setEditing(true)} aria-label={`Rename chapter ${section.title}`}>Rename</Button>
              <Button size="sm" variant="danger" disabled={busy || hasLessons} onClick={() => setConfirming(true)}
                title={hasLessons ? "Delete the lessons first" : undefined} aria-label={`Delete chapter ${section.title}`}>Delete</Button>
            </div>
          )}
        </div>
      )}
      {!locked && hasLessons && <p className="mt-1 text-xs text-gray-600">Delete a chapter's lessons before deleting the chapter.</p>}

      <ul className="mt-3 space-y-2">
        {section.lessons.map((lesson, i) => (
          <LessonRow key={lesson.id} courseId={courseId} sectionId={section.id} lesson={lesson} index={i}
            count={section.lessons.length} locked={locked} busy={busy} perform={perform} onMove={(d) => moveLesson(i, d)} />
        ))}
        {!hasLessons && <li className="text-sm text-gray-600">No lessons in this chapter yet.</li>}
      </ul>

      {!locked && (addingLesson ? (
        <div className="mt-3">
          <LessonForm busy={busy} onCancel={() => setAddingLesson(false)} onSubmit={(v) =>
            void perform(async () => {
              await createLesson(courseId, section.id, {
                title: v.title.trim(),
                contentType: v.contentType,
                ...(v.description.trim() && { description: v.description }),
                ...(v.contentType !== "TEXT" && { contentUrl: v.contentUrl.trim() }),
                ...(v.contentType === "TEXT" && { content: v.content }),
                ...(v.contentType === "VIDEO" && { durationSeconds: Number(v.durationSeconds) }),
              });
              setAddingLesson(false);
            }, "Lesson added.")} />
        </div>
      ) : (
        <Button className="mt-3" size="sm" variant="secondary" disabled={busy} onClick={() => setAddingLesson(true)}>Add lesson</Button>
      ))}

      {confirming && (
        <ConfirmDialog open danger title="Delete this chapter?" confirmLabel="Delete chapter" busy={busy}
          onConfirm={() => void perform(() => deleteSection(courseId, section.id), "Chapter deleted.").then(() => setConfirming(false))}
          onCancel={() => setConfirming(false)}>
          "{section.title}" will be removed from the course.
        </ConfirmDialog>
      )}
    </li>
  );
};

export default SectionItem;

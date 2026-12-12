import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import {
  createSection,
  listSections,
  reorderSections,
  type CourseStatus,
} from "../../services/instructorService";
import FormField from "./FormField";
import { INPUT_CLASS, instructorErrorMessage, isForbidden, moveItem } from "./helpers";
import type { Perform } from "./LessonRow";
import SectionItem from "./SectionItem";
import { useGuardedAction } from "./useGuardedAction";

interface ContentTabProps {
  courseId: string;
  status: CourseStatus;
}

const ContentTab = ({ courseId, status }: ContentTabProps) => {
  const toast = useToast();
  const { data, error, loading, reload } = useAsync((signal) => listSections(courseId, signal), [courseId]);
  const { busy, run } = useGuardedAction();
  const [newTitle, setNewTitle] = useState("");
  const [titleError, setTitleError] = useState<string | undefined>();
  // The backend refuses every content write unless the course is a DRAFT (COURSE_CONTENT_LOCKED).
  const locked = status !== "DRAFT";

  // One shared write path: guard against double submit, toast the result, then reload the outline.
  const perform: Perform = (work, success) =>
    run(async () => {
      try {
        await work();
        toast.show(success, "success");
      } catch (err) {
        toast.show(instructorErrorMessage(err), "error");
      }
      reload();
    });

  const addSection = (event: FormEvent) => {
    event.preventDefault();
    if (!newTitle.trim()) return setTitleError("Title is required");
    setTitleError(undefined);
    void perform(async () => {
      await createSection(courseId, { title: newTitle.trim() });
      setNewTitle("");
    }, "Chapter added.");
  };

  const moveSection = (from: number, delta: -1 | 1) => {
    const ids = moveItem((data ?? []).map((s) => s.id), from, delta);
    void perform(() => reorderSections(courseId, ids), "Chapter order saved.");
  };

  if (isForbidden(error)) {
    return (
      <p role="alert" className="rounded-lg border border-amber-300 bg-amber-50 p-4 text-amber-900">
        Only the course owner can edit the content.
      </p>
    );
  }

  return (
    <div className="space-y-4">
      {locked && (
        <p role="status" className="rounded-lg border border-amber-400 bg-amber-50 p-4 text-sm text-amber-900">
          Chapters and lessons can only be changed while the course is a draft. This course is{" "}
          {status === "PUBLISHED" ? "published" : "hidden"}, so its content is read-only because learners may already have progress on it.
        </p>
      )}

      {!locked && (
        <form onSubmit={addSection} noValidate className="rounded-xl border border-gray-200 bg-white p-4">
          <FormField id="new-section" label="New chapter title" error={titleError}>
            <input id="new-section" className={INPUT_CLASS} value={newTitle} maxLength={200} disabled={busy}
              aria-describedby="new-section-msg" onChange={(e) => setNewTitle(e.target.value)} />
          </FormField>
          <Button type="submit" className="mt-2" loading={busy}>Add chapter</Button>
        </form>
      )}

      <div aria-live="polite">
        {loading && !data && <Spinner />}
        {error !== undefined && <ErrorMessage error={error} onRetry={reload} />}
        {data && data.length === 0 && (
          <EmptyState title="No chapters yet" description={locked ? undefined : "Add a chapter, then add lessons to it."} />
        )}
      </div>

      {data && data.length > 0 && (
        <ol className="space-y-4">
          {data.map((section, index) => (
            // Keyed by position too, so a reorder remounts rows and drops stale edit state.
            <SectionItem key={`${section.id}-${section.position}`} courseId={courseId} section={section}
              index={index} count={data.length} locked={locked} busy={busy} perform={perform}
              onMove={(delta) => moveSection(index, delta)} />
          ))}
        </ol>
      )}
    </div>
  );
};

export default ContentTab;

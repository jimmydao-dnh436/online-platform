import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import {
  CONTENT_TYPES,
  type ContentType,
  type Lesson,
} from "../../services/instructorService";
import FormField from "./FormField";
import { safeHttpUrl } from "../../lib/safeUrl";
import { enumLabel, INPUT_CLASS } from "./helpers";

export interface LessonValues {
  title: string;
  description: string;
  contentType: ContentType;
  contentUrl: string;
  content: string;
  durationSeconds: string;
}

interface LessonFormProps {
  /** Present when editing: the content type is then fixed (the backend cannot change it). */
  lesson?: Lesson;
  busy: boolean;
  onSubmit: (values: LessonValues) => void;
  onCancel: () => void;
}

// Which material fields each type needs, mirroring CourseContentService.validateMaterial.
const needsUrl = (type: ContentType) => type !== "TEXT";

const validate = (v: LessonValues): Record<string, string> => {
  const errors: Record<string, string> = {};
  if (!v.title.trim()) errors.title = "Title is required";
  else if (v.title.length > 200) errors.title = "Title must be at most 200 characters";
  if (needsUrl(v.contentType)) {
    const url = v.contentUrl.trim();
    if (!url) errors.contentUrl = "A link is required for this lesson type";
    else if (url.length > 500) errors.contentUrl = "Link must be at most 500 characters";
    else if (!safeHttpUrl(url)) errors.contentUrl = "Enter a full http or https link without a username";
  }
  if (v.contentType === "TEXT" && !v.content.trim()) errors.content = "Text is required for a text lesson";
  if (v.content.length > 100000) errors.content = "Text must be at most 100000 characters";
  if (v.contentType === "VIDEO") {
    const seconds = Number(v.durationSeconds);
    if (!Number.isInteger(seconds) || seconds < 1) errors.durationSeconds = "Enter the length in whole seconds (at least 1)";
  }
  return errors;
};

const LessonForm = ({ lesson, busy, onSubmit, onCancel }: LessonFormProps) => {
  const [values, setValues] = useState<LessonValues>({
    title: lesson?.title ?? "",
    description: lesson?.description ?? "",
    contentType: lesson?.contentType ?? "VIDEO",
    contentUrl: lesson?.contentUrl ?? "",
    content: lesson?.content ?? "",
    durationSeconds: lesson?.durationSeconds ? String(lesson.durationSeconds) : "",
  });
  const [errors, setErrors] = useState<Record<string, string>>({});
  const prefix = `lesson-${lesson?.id ?? "new"}`;
  const set = <K extends keyof LessonValues>(key: K, value: LessonValues[K]) =>
    setValues((current) => ({ ...current, [key]: value }));

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    const found = validate(values);
    setErrors(found);
    if (Object.keys(found).length === 0) onSubmit(values);
  };

  const type = values.contentType;
  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-3 rounded-lg border border-blue-200 bg-blue-50 p-4">
      <FormField id={`${prefix}-title`} label="Lesson title" required error={errors.title}>
        <input id={`${prefix}-title`} className={INPUT_CLASS} value={values.title} maxLength={200}
          disabled={busy} aria-describedby={`${prefix}-title-msg`} onChange={(e) => set("title", e.target.value)} />
      </FormField>
      <FormField id={`${prefix}-type`} label="Type" hint={lesson ? "The type cannot be changed after creation." : undefined}>
        <select id={`${prefix}-type`} className={INPUT_CLASS} value={type} disabled={busy || !!lesson}
          aria-describedby={`${prefix}-type-msg`} onChange={(e) => set("contentType", e.target.value as ContentType)}>
          {CONTENT_TYPES.map((t) => <option key={t} value={t}>{enumLabel(t)}</option>)}
        </select>
      </FormField>
      {needsUrl(type) && (
        <FormField id={`${prefix}-url`} label="Material link" required error={errors.contentUrl} hint="A full http or https address.">
          <input id={`${prefix}-url`} type="url" inputMode="url" className={INPUT_CLASS} value={values.contentUrl}
            maxLength={500} disabled={busy} aria-describedby={`${prefix}-url-msg`} onChange={(e) => set("contentUrl", e.target.value)} />
        </FormField>
      )}
      {type === "VIDEO" && (
        <FormField id={`${prefix}-duration`} label="Length (seconds)" required error={errors.durationSeconds}>
          <input id={`${prefix}-duration`} type="number" min={1} step={1} className={INPUT_CLASS} value={values.durationSeconds}
            disabled={busy} aria-describedby={`${prefix}-duration-msg`} onChange={(e) => set("durationSeconds", e.target.value)} />
        </FormField>
      )}
      {type === "TEXT" && (
        <FormField id={`${prefix}-content`} label="Text" required error={errors.content} hint="Up to 100000 characters.">
          <textarea id={`${prefix}-content`} rows={6} className={INPUT_CLASS} value={values.content} maxLength={100000}
            disabled={busy} aria-describedby={`${prefix}-content-msg`} onChange={(e) => set("content", e.target.value)} />
        </FormField>
      )}
      <FormField id={`${prefix}-desc`} label="Description">
        <textarea id={`${prefix}-desc`} rows={2} className={INPUT_CLASS} value={values.description} maxLength={10000}
          disabled={busy} aria-describedby={`${prefix}-desc-msg`} onChange={(e) => set("description", e.target.value)} />
      </FormField>
      <div className="flex flex-wrap gap-2">
        <Button type="submit" size="sm" loading={busy}>{lesson ? "Save lesson" : "Add lesson"}</Button>
        <Button variant="secondary" size="sm" onClick={onCancel} disabled={busy}>Cancel</Button>
      </div>
    </form>
  );
};

export default LessonForm;

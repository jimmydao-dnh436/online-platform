import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import {
  CONTENT_TYPES,
  type ContentType,
  type Lesson,
} from "../../services/instructorService";
import FormField from "./FormField";
import { safeHttpUrl } from "../../lib/safeUrl";
import { CONTENT_TYPE_LABELS, labelFor } from "../../lib/labels";
import { INPUT_CLASS } from "./helpers";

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
  if (v.contentType === "TEXT" && !v.content.trim()) errors.content = "Text is required for a reading lesson";
  if (v.content.length > 100000) errors.content = "Text must be at most 100000 characters";
  if (v.contentType === "VIDEO") {
    const seconds = Number(v.durationSeconds);
    if (!Number.isInteger(seconds) || seconds < 1) errors.durationSeconds = "Enter the length in whole minutes and seconds (at least 1 second)";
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
  // The API stores one number of seconds; people type minutes and seconds.
  const [length, setLength] = useState(() => {
    const total = lesson?.durationSeconds ?? 0;
    return { minutes: total ? String(Math.floor(total / 60)) : "", seconds: total ? String(total % 60) : "" };
  });
  const set = <K extends keyof LessonValues>(key: K, value: LessonValues[K]) =>
    setValues((current) => ({ ...current, [key]: value }));

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    const found = validate(values);
    setErrors(found);
    if (Object.keys(found).length === 0) onSubmit(values);
  };

  const setLengthPart = (part: "minutes" | "seconds", value: string) => {
    const next = { ...length, [part]: value };
    setLength(next);
    set("durationSeconds", next.minutes || next.seconds ? String(Number(next.minutes || 0) * 60 + Number(next.seconds || 0)) : "");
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
          {CONTENT_TYPES.map((t) => <option key={t} value={t}>{labelFor(CONTENT_TYPE_LABELS, t)}</option>)}
        </select>
      </FormField>
      {needsUrl(type) && (
        <FormField id={`${prefix}-url`} label="Material link" required error={errors.contentUrl} hint="A full http or https address.">
          <input id={`${prefix}-url`} type="url" inputMode="url" className={INPUT_CLASS} value={values.contentUrl}
            maxLength={500} disabled={busy} aria-describedby={`${prefix}-url-msg`} onChange={(e) => set("contentUrl", e.target.value)} />
        </FormField>
      )}
      {type === "VIDEO" && (
        <div className="grid grid-cols-2 gap-3">
          <FormField id={`${prefix}-duration`} label="Length: minutes" required error={errors.durationSeconds}>
            <input id={`${prefix}-duration`} type="number" min={0} step={1} className={INPUT_CLASS} value={length.minutes}
              disabled={busy} aria-describedby={`${prefix}-duration-msg`} onChange={(e) => setLengthPart("minutes", e.target.value)} />
          </FormField>
          <FormField id={`${prefix}-seconds`} label="Seconds">
            <input id={`${prefix}-seconds`} type="number" min={0} max={59} step={1} className={INPUT_CLASS} value={length.seconds}
              disabled={busy} onChange={(e) => setLengthPart("seconds", e.target.value)} />
          </FormField>
        </div>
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

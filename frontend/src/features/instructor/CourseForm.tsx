import { useEffect, useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { COURSE_LEVEL_LABELS } from "../../lib/labels";
import { safeHttpUrl } from "../../lib/safeUrl";
import {
  COURSE_LEVELS,
  listCategories,
  type CourseLevel,
} from "../../services/instructorService";
import FormField from "./FormField";
import {
  fieldErrorsOf,
  INPUT_CLASS,
  instructorErrorMessage,
} from "./helpers";
import { useGuardedAction } from "./useGuardedAction";

export interface CourseFormValues {
  title: string;
  subtitle: string;
  description: string;
  level: CourseLevel;
  requirements: string;
  thumbnailUrl: string;
  categoryId: string;
}

interface CourseFormProps {
  initial: CourseFormValues;
  submitLabel: string;
  /** Category of an existing course; kept selectable even if it is no longer public. */
  currentCategory?: { id: string; title: string | null };
  /** Disables every control (e.g. the caller lacks permission). */
  readOnly?: boolean;
  /**
   * Performs the save. Throw to report a failure: the form shows field errors and a message.
   * Conflicts that need their own UI should be handled by the caller and not thrown.
   */
  onSubmit: (values: CourseFormValues) => Promise<void>;
  /** Reports whether the fields differ from `initial`, so the caller can guard actions that remount the form. */
  onDirtyChange?: (dirty: boolean) => void;
}

// Limits copied from CreateCourseRequest / UpdateCourseRequest so most mistakes are caught before
// the request; the server stays the authority and its field errors are shown too.
const validate = (values: CourseFormValues): Record<string, string> => {
  const errors: Record<string, string> = {};
  if (!values.title.trim()) errors.title = "Title is required";
  else if (values.title.length > 200) errors.title = "Title must be at most 200 characters";
  if (values.subtitle.length > 200) errors.subtitle = "Subtitle must be at most 200 characters";
  if (values.description.length > 10000)
    errors.description = "Description must be at most 10000 characters";
  if (values.requirements.length > 5000)
    errors.requirements = "Requirements must be at most 5000 characters";
  if (!values.categoryId) errors.categoryId = "Category is required";
  const thumb = values.thumbnailUrl.trim();
  if (thumb.length > 500) errors.thumbnailUrl = "Link must be at most 500 characters";
  else if (thumb && !safeHttpUrl(thumb))
    errors.thumbnailUrl = "Enter a full http or https link";
  return errors;
};

const CourseForm = ({
  initial,
  submitLabel,
  currentCategory,
  readOnly = false,
  onSubmit,
  onDirtyChange,
}: CourseFormProps) => {
  const [values, setValues] = useState<CourseFormValues>(initial);
  // Same key order on both sides (setValues spreads the previous object), so JSON compares fields.
  const dirty = JSON.stringify(values) !== JSON.stringify(initial);
  useEffect(() => {
    onDirtyChange?.(dirty);
  }, [dirty, onDirtyChange]);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<unknown>(undefined);
  const { busy, run } = useGuardedAction();

  const categories = useAsync((signal) => listCategories(signal), []);

  const set = <K extends keyof CourseFormValues>(key: K, value: CourseFormValues[K]) =>
    setValues((current) => ({ ...current, [key]: value }));

  // The public list hides PRIVATE categories; an existing course may still sit in one.
  const options = [...(categories.data ?? [])].map((c) => ({ id: c.id, title: c.title }));
  if (currentCategory && !options.some((o) => o.id === currentCategory.id)) {
    options.unshift({
      id: currentCategory.id,
      title: currentCategory.title ?? "Current category",
    });
  }

  const handleSubmit = (event: FormEvent) => {
    event.preventDefault();
    const clientErrors = validate(values);
    setErrors(clientErrors);
    setFormError(undefined);
    if (Object.keys(clientErrors).length > 0) return;

    void run(async () => {
      try {
        await onSubmit({ ...values, title: values.title.trim(), thumbnailUrl: values.thumbnailUrl.trim() });
      } catch (err) {
        setErrors(fieldErrorsOf(err));
        setFormError(err);
      }
    });
  };

  const disabled = readOnly || busy;
  const describedBy = (id: string) => `${id}-msg`;

  return (
    <form onSubmit={handleSubmit} noValidate className="space-y-4">
      {formError !== undefined && (
        <div role="alert" className="rounded-lg border border-red-300 bg-red-50 p-4 text-red-800">
          {instructorErrorMessage(formError)}
        </div>
      )}

      <FormField id="course-title" label="Title" required error={errors.title}>
        <input
          id="course-title"
          className={INPUT_CLASS}
          value={values.title}
          maxLength={200}
          disabled={disabled}
          aria-invalid={errors.title ? true : undefined}
          aria-describedby={describedBy("course-title")}
          onChange={(e) => set("title", e.target.value)}
        />
      </FormField>

      <FormField id="course-subtitle" label="Subtitle" error={errors.subtitle}>
        <input
          id="course-subtitle"
          className={INPUT_CLASS}
          value={values.subtitle}
          maxLength={200}
          disabled={disabled}
          aria-invalid={errors.subtitle ? true : undefined}
          aria-describedby={describedBy("course-subtitle")}
          onChange={(e) => set("subtitle", e.target.value)}
        />
      </FormField>

      <div className="grid gap-4 sm:grid-cols-2">
        <FormField id="course-category" label="Category" required error={errors.categoryId}>
          <select
            id="course-category"
            className={INPUT_CLASS}
            value={values.categoryId}
            disabled={disabled || (categories.loading && !currentCategory)}
            aria-invalid={errors.categoryId ? true : undefined}
            aria-describedby={describedBy("course-category")}
            onChange={(e) => set("categoryId", e.target.value)}
          >
            <option value="">Select a category</option>
            {options.map((option) => (
              <option key={option.id} value={option.id}>
                {option.title}
              </option>
            ))}
          </select>
        </FormField>

        <FormField id="course-level" label="Level" required error={errors.level}>
          <select
            id="course-level"
            className={INPUT_CLASS}
            value={values.level}
            disabled={disabled}
            aria-describedby={describedBy("course-level")}
            onChange={(e) => set("level", e.target.value as CourseLevel)}
          >
            {COURSE_LEVELS.map((level) => (
              <option key={level} value={level}>
                {COURSE_LEVEL_LABELS[level]}
              </option>
            ))}
          </select>
        </FormField>
      </div>

      {categories.loading && !categories.data && <Spinner label="Loading categories" />}
      {categories.error !== undefined && (
        <ErrorMessage error={categories.error} onRetry={categories.reload} />
      )}

      <FormField
        id="course-description"
        label="Description"
        error={errors.description}
        hint="Up to 10000 characters."
      >
        <textarea
          id="course-description"
          rows={5}
          className={INPUT_CLASS}
          value={values.description}
          maxLength={10000}
          disabled={disabled}
          aria-invalid={errors.description ? true : undefined}
          aria-describedby={describedBy("course-description")}
          onChange={(e) => set("description", e.target.value)}
        />
      </FormField>

      <FormField
        id="course-requirements"
        label="Requirements"
        error={errors.requirements}
        hint="What learners should know before starting."
      >
        <textarea
          id="course-requirements"
          rows={3}
          className={INPUT_CLASS}
          value={values.requirements}
          maxLength={5000}
          disabled={disabled}
          aria-invalid={errors.requirements ? true : undefined}
          aria-describedby={describedBy("course-requirements")}
          onChange={(e) => set("requirements", e.target.value)}
        />
      </FormField>

      <FormField
        id="course-thumbnail"
        label="Thumbnail link"
        error={errors.thumbnailUrl}
        hint="Optional. A full http or https image address."
      >
        <input
          id="course-thumbnail"
          type="url"
          inputMode="url"
          className={INPUT_CLASS}
          value={values.thumbnailUrl}
          maxLength={500}
          disabled={disabled}
          aria-invalid={errors.thumbnailUrl ? true : undefined}
          aria-describedby={describedBy("course-thumbnail")}
          onChange={(e) => set("thumbnailUrl", e.target.value)}
        />
      </FormField>

      {!readOnly && (
        <Button type="submit" loading={busy}>
          {submitLabel}
        </Button>
      )}
    </form>
  );
};

export default CourseForm;

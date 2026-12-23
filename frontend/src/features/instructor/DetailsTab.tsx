import { useState } from "react";
import { Link } from "react-router-dom";
import Button from "../../components/ui/Button";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import {
  changeVisibility,
  listCategories,
  updateCourse,
  type Course,
} from "../../services/instructorService";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import CourseForm, { type CourseFormValues } from "./CourseForm";
import { safeHttpUrl } from "../../lib/safeUrl";
import { formatDateTime, instructorErrorMessage, isVersionConflict } from "./helpers";
import StatusBadge from "./StatusBadge";
import { useGuardedAction } from "./useGuardedAction";

interface DetailsTabProps {
  course: Course;
  /** True while the course is being fetched again (after a conflict). */
  reloading: boolean;
  /** Receives the course returned by a successful write (it carries the new version). */
  onChange: (course: Course) => void;
  /** Discards local state and loads the course from the server again. */
  onReload: () => void;
}

const toFormValues = (course: Course): CourseFormValues => ({
  title: course.title,
  subtitle: course.subtitle ?? "",
  description: course.description ?? "",
  level: course.level,
  requirements: course.requirements ?? "",
  thumbnailUrl: course.thumbnailUrl ?? "",
  categoryId: course.categoryId,
});

const DetailsTab = ({ course, reloading, onChange, onReload }: DetailsTabProps) => {
  const toast = useToast();
  const [conflict, setConflict] = useState(false);
  const [visibilityError, setVisibilityError] = useState<string | null>(null);
  const [confirmHide, setConfirmHide] = useState(false);
  const [confirmPublish, setConfirmPublish] = useState(false);
  const visibility = useGuardedAction();
  // Only public categories are listed. A course in a private one has no public page, so it is not linked.
  const categories = useAsync((signal) => listCategories(signal), []);
  const hasPublicPage = categories.data?.some((category) => category.id === course.categoryId) ?? false;
  // A visibility change returns a new course version, which remounts the form (key below) and would
  // silently drop unsaved edits. Rather than merge two sources of truth, the change is blocked
  // while the form is dirty; "Discard changes" bumps `formEpoch` to reset the form on purpose.
  const [formDirty, setFormDirty] = useState(false);
  const [formEpoch, setFormEpoch] = useState(0);

  const handleSave = async (values: CourseFormValues) => {
    try {
      // Every field is sent: "" clears a nullable text field on the server, so removing text works.
      const updated = await updateCourse(course.id, {
        title: values.title,
        subtitle: values.subtitle,
        description: values.description,
        level: values.level,
        requirements: values.requirements,
        thumbnailUrl: values.thumbnailUrl,
        categoryId: values.categoryId,
        expectedVersion: course.version,
      });
      setConflict(false);
      onChange(updated);
      toast.show("Course details saved.", "success");
    } catch (err) {
      if (isVersionConflict(err)) {
        // Never overwrite silently: the author decides to reload the newer state.
        setConflict(true);
        return;
      }
      toast.show(instructorErrorMessage(err), "error");
      throw err;
    }
  };

  const setVisibility = (target: "PUBLISHED" | "HIDDEN") =>
    visibility.run(async () => {
      setVisibilityError(null);
      try {
        const updated = await changeVisibility(course.id, target, course.version);
        setConflict(false);
        onChange(updated);
        toast.show(
          target === "PUBLISHED" ? "Course published." : "Course hidden from the catalogue.",
          "success",
        );
      } catch (err) {
        if (isVersionConflict(err)) {
          setConflict(true);
        } else {
          const message = instructorErrorMessage(err);
          setVisibilityError(message);
          toast.show(message, "error");
        }
      } finally {
        setConfirmHide(false);
        setConfirmPublish(false);
      }
    });

  const thumbnail = safeHttpUrl(course.thumbnailUrl);

  return (
    <div className="space-y-6">
      {conflict && (
        <div role="alert" className="rounded-lg border border-amber-400 bg-amber-50 p-4 text-amber-900">
          <p className="font-semibold">This course was changed elsewhere</p>
          <p className="mt-1 text-sm">
            Your changes were not saved. Reload to see the latest version, then apply them again.
          </p>
          <Button className="mt-3" variant="secondary" size="sm" onClick={onReload} loading={reloading}>
            Reload
          </Button>
        </div>
      )}

      <section aria-labelledby="visibility-heading" className="rounded-xl border border-gray-200 bg-white p-5">
        <div className="flex flex-wrap items-center gap-3">
          <h2 id="visibility-heading" className="text-lg font-semibold">
            Visibility
          </h2>
          <StatusBadge status={course.status} />
        </div>
        <dl className="mt-3 grid gap-x-6 gap-y-1 text-sm text-gray-700 sm:grid-cols-2">
          <div>
            <dt className="inline font-medium">Published: </dt>
            <dd className="inline">{formatDateTime(course.publishedAt, "Not published yet")}</dd>
          </div>
        </dl>
        {course.status === "PUBLISHED" && hasPublicPage && (
          <Link to={`/courses/${course.slug}`} className="mt-2 inline-block text-sm font-semibold text-blue-800 underline">
            View course page
          </Link>
        )}

        {course.status === "DRAFT" && (
          <p className="mt-3 text-sm text-gray-700">
            This course is a draft and is not visible to learners. Publishing needs at least one
            module and one lesson with material. After publishing, modules and lessons can no
            longer be changed.
          </p>
        )}
        {course.status === "PUBLISHED" && categories.data && (
          <p className="mt-3 text-sm text-gray-700">
            {hasPublicPage
              ? "This course is visible in the catalogue."
              : "This course is in a private category, so it has no public page. Enrolled learners still reach it from My learning."}
          </p>
        )}
        {course.status === "HIDDEN" && !course.hiddenByAdmin && (
          <p className="mt-3 text-sm text-gray-700">
            You hid this course. It is not in the catalogue, and there are no new enrolments, assessment
            starts, offline downloads or announcements. Enrolled learners can still open its lessons.
          </p>
        )}
        {course.hiddenByAdmin && (
          <p role="alert" className="mt-3 rounded-lg border border-amber-400 bg-amber-50 p-3 text-sm text-amber-900">
            An administrator hid this course. Only an administrator can make it visible again.
          </p>
        )}
        {visibilityError && (
          <p role="alert" className="mt-3 rounded-lg border border-red-300 bg-red-50 p-3 text-sm text-red-800">
            {visibilityError}
          </p>
        )}

        {formDirty && (
          <div role="status" className="mt-3 rounded-lg border border-amber-400 bg-amber-50 p-3 text-sm text-amber-900">
            <p>
              You have unsaved changes in the course information below. Save them or discard them
              before changing visibility, otherwise they would be lost.
            </p>
            <Button className="mt-2" variant="secondary" size="sm" onClick={() => setFormEpoch((n) => n + 1)}>
              Discard changes
            </Button>
          </div>
        )}

        <div className="mt-4 flex flex-wrap gap-3">
          {(course.status === "DRAFT" || (course.status === "HIDDEN" && !course.hiddenByAdmin)) && (
            <Button onClick={() => { if (course.status === "DRAFT") setConfirmPublish(true); else void setVisibility("PUBLISHED"); }} loading={visibility.busy} disabled={formDirty}>
              {course.status === "DRAFT" ? "Publish course" : "Publish again"}
            </Button>
          )}
          {course.status === "PUBLISHED" && !course.hiddenByAdmin && (
            <Button variant="secondary" onClick={() => setConfirmHide(true)} disabled={visibility.busy || formDirty}>
              Hide course
            </Button>
          )}
        </div>
      </section>

      <section aria-labelledby="details-heading" className="rounded-xl border border-gray-200 bg-white p-5">
        <h2 id="details-heading" className="text-lg font-semibold">
          Course information
        </h2>
        {thumbnail && (
          <img
            src={thumbnail}
            alt=""
            referrerPolicy="no-referrer"
            className="mt-3 h-32 w-full max-w-xs rounded-lg object-cover"
          />
        )}
        <div className="mt-4">
          {/* Re-keyed by version so the fields reset to the saved or reloaded values. */}
          <CourseForm
            key={`${course.version}-${formEpoch}`}
            onDirtyChange={setFormDirty}
            initial={toFormValues(course)}
            currentCategory={{ id: course.categoryId, title: course.categoryTitle }}
            submitLabel="Save changes"
            onSubmit={handleSave}
          />
        </div>
      </section>

      {confirmHide && (
        <ConfirmDialog open danger
          title="Hide this course?"
          confirmLabel="Hide course"
          busy={visibility.busy}
          onConfirm={() => void setVisibility("HIDDEN")}
          onCancel={() => setConfirmHide(false)}
        >
          <p>It will disappear from the catalogue. While it is hidden, nobody can enrol, start an assessment or
          download it for offline use, and no announcements or reminders are sent.</p>
          <p className="mt-2">Enrolled learners can still open its lessons.</p>
        </ConfirmDialog>
      )}
      {confirmPublish && (
        <ConfirmDialog open
          title="Publish this course?"
          confirmLabel="Publish"
          busy={visibility.busy}
          onConfirm={() => void setVisibility("PUBLISHED")}
          onCancel={() => setConfirmPublish(false)}
        >
          Learners will be able to find it and enrol. After publishing, its modules and lessons can no longer be changed.
        </ConfirmDialog>
      )}
    </div>
  );
};

export default DetailsTab;

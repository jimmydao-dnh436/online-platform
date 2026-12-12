import { useState } from "react";
import { Link, useLocation, useParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import { ApiError } from "../../services/errors";
import { getCourse } from "../../services/courseService";
import {
  enrol,
  getEnrolment,
  leaveCourse,
  learningErrorMessage,
} from "../../services/learningService";
import { useAuth } from "../../useAuth";
import { CONTENT_TYPE_LABELS, LEVEL_LABELS, formatDuration } from "./format";
import Thumbnail from "./Thumbnail";

const CourseDetail = () => {
  const { slug = "" } = useParams();
  const location = useLocation();
  const toast = useToast();
  const { isAuthenticated, isAdmin, isLoading: authLoading } = useAuth();

  const course = useAsync((signal) => getCourse(slug, signal), [slug]);
  const courseId = course.data?.id;

  // Only a signed-in non-admin can have an enrolment; guests and admins skip the request.
  const canEnrol = isAuthenticated && !isAdmin;
  const enrolment = useAsync(
    (signal) =>
      courseId && canEnrol ? getEnrolment(courseId, signal) : Promise.resolve(null),
    [courseId, canEnrol],
  );

  const [busy, setBusy] = useState(false);
  const [confirmingLeave, setConfirmingLeave] = useState(false);

  const runAction = async (action: () => Promise<unknown>, success: string) => {
    setBusy(true);
    try {
      await action();
      toast.show(success, "success");
      setConfirmingLeave(false);
    } catch (err) {
      toast.show(learningErrorMessage(err), "error");
    } finally {
      setBusy(false);
      // Re-read the real state even after a failure (e.g. ALREADY_ENROLLED means we are enrolled).
      enrolment.reload();
    }
  };

  if (course.loading && !course.data) {
    return (
      <div className="flex justify-center py-24">
        <Spinner size={32} label="Loading course" />
      </div>
    );
  }

  if (course.error || !course.data) {
    const notFound = course.error instanceof ApiError && course.error.status === 404;
    return (
      <div className="mx-auto w-full max-w-3xl px-4 sm:px-6">
        {notFound ? (
          <EmptyState
            title="Course not found"
            description="It may have been unpublished or the link is wrong."
            action={<Link className="text-blue-700 underline" to="/courses">Browse courses</Link>}
          />
        ) : (
          <ErrorMessage error={course.error} onRetry={course.reload} />
        )}
      </div>
    );
  }

  const data = course.data;
  const enrolled = enrolment.data;
  const lessonCount = data.sections.reduce((sum, section) => sum + section.lessons.length, 0);
  // Same-origin path with its query, so LogIn sends the visitor back here after logging in.
  const from = `${location.pathname}${location.search}`;

  const renderAction = () => {
    if (authLoading || (canEnrol && enrolment.loading)) {
      return <Spinner label="Checking your enrolment" />;
    }
    if (!isAuthenticated) {
      return (
        <Link
          to="/auth/login"
          state={{ from }}
          className="inline-flex items-center justify-center rounded-lg bg-blue-700 px-4 py-2 font-medium text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
        >
          Log in to enrol
        </Link>
      );
    }
    if (isAdmin) {
      return (
        <p className="text-sm text-gray-700">Administrator accounts do not study courses.</p>
      );
    }
    if (enrolment.error) {
      return <ErrorMessage error={enrolment.error} onRetry={enrolment.reload} />;
    }
    if (!enrolled) {
      return (
        <Button loading={busy} onClick={() => void runAction(() => enrol(data.id), "You are enrolled.")}>
          Enrol
        </Button>
      );
    }
    return (
      <div className="flex flex-col gap-3">
        <div className="flex flex-wrap items-center gap-3">
          <Link
            to={`/learn/${data.id}`}
            className="inline-flex items-center justify-center rounded-lg bg-blue-700 px-4 py-2 font-medium text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
          >
            Continue learning
          </Link>
          {/* A completed course cannot be left (ENROLMENT_COMPLETED), so the button is not offered. */}
          {enrolled.status === "ACTIVE" && !confirmingLeave && (
            <Button variant="secondary" onClick={() => setConfirmingLeave(true)}>
              Leave course
            </Button>
          )}
          <span className="text-sm text-gray-700">
            {enrolled.status === "COMPLETED" ? "Completed" : `${enrolled.progressPercent}% complete`}
          </span>
        </div>
        {confirmingLeave && (
          <div role="group" aria-label="Confirm leaving the course" className="rounded-lg border border-red-200 bg-red-50 p-3">
            <p className="text-sm text-red-900">
              Leave this course? Your progress is kept if you enrol again later.
            </p>
            <div className="mt-2 flex gap-2">
              <Button
                variant="danger"
                size="sm"
                loading={busy}
                onClick={() => void runAction(() => leaveCourse(data.id), "You left the course.")}
              >
                Yes, leave
              </Button>
              <Button variant="secondary" size="sm" disabled={busy} onClick={() => setConfirmingLeave(false)}>
                Cancel
              </Button>
            </div>
          </div>
        )}
      </div>
    );
  };

  return (
    <div className="mx-auto w-full max-w-5xl px-4 sm:px-6">
      <nav aria-label="Breadcrumb" className="text-sm text-gray-700">
        <Link to="/courses" className="underline">Courses</Link>
      </nav>

      <div className="mt-4 grid gap-6 md:grid-cols-[1fr_20rem]">
        <header className="min-w-0">
          <h1 className="text-3xl font-bold text-gray-900 break-words">{data.title}</h1>
          {data.subTitle && <p className="mt-2 text-lg text-gray-700 break-words">{data.subTitle}</p>}
          <p className="mt-3 flex flex-wrap gap-2 text-sm text-gray-700">
            {data.categoryName && (
              <span className="rounded-full bg-gray-100 px-2 py-0.5">{data.categoryName}</span>
            )}
            {data.level && (
              <span className="rounded-full bg-blue-50 px-2 py-0.5 text-blue-800">
                {LEVEL_LABELS[data.level]}
              </span>
            )}
            <span className="rounded-full bg-gray-100 px-2 py-0.5">
              {lessonCount} {lessonCount === 1 ? "lesson" : "lessons"}
            </span>
          </p>
          <div className="mt-6" aria-live="polite">{renderAction()}</div>
        </header>
        <Thumbnail
          url={data.thumbnailUrl}
          alt={`Cover image for ${data.title}`}
          className="aspect-video w-full rounded-xl md:order-last"
        />
      </div>

      {data.description && (
        <section className="mt-8" aria-labelledby="about-heading">
          <h2 id="about-heading" className="text-xl font-semibold text-gray-900">About this course</h2>
          {/* Rendered as text (never as HTML): descriptions are instructor-authored. */}
          <p className="mt-2 whitespace-pre-line break-words text-gray-800">{data.description}</p>
        </section>
      )}

      {data.requirements && (
        <section className="mt-8" aria-labelledby="requirements-heading">
          <h2 id="requirements-heading" className="text-xl font-semibold text-gray-900">Requirements</h2>
          <p className="mt-2 whitespace-pre-line break-words text-gray-800">{data.requirements}</p>
        </section>
      )}

      <section className="mt-8" aria-labelledby="syllabus-heading">
        <h2 id="syllabus-heading" className="text-xl font-semibold text-gray-900">Syllabus</h2>
        {data.sections.length === 0 ? (
          <p className="mt-2 text-gray-700">The instructor has not added any lessons yet.</p>
        ) : (
          <ol className="mt-3 flex flex-col gap-4">
            {data.sections.map((section) => (
              <li key={section.id} className="rounded-xl border border-gray-200 bg-white p-4">
                <h3 className="font-semibold text-gray-900 break-words">{section.title}</h3>
                {section.description && (
                  <p className="mt-1 text-sm text-gray-700 break-words">{section.description}</p>
                )}
                <ol className="mt-3 divide-y divide-gray-100">
                  {section.lessons.map((lesson) => (
                    <li key={lesson.id} className="flex flex-wrap items-baseline justify-between gap-x-4 py-2">
                      <span className="min-w-0 break-words text-gray-900">{lesson.title}</span>
                      <span className="text-sm text-gray-700">
                        {CONTENT_TYPE_LABELS[lesson.contentType] ?? lesson.contentType}
                        {formatDuration(lesson.durationSeconds) &&
                          ` · ${formatDuration(lesson.durationSeconds)}`}
                      </span>
                    </li>
                  ))}
                </ol>
              </li>
            ))}
          </ol>
        )}
      </section>
    </div>
  );
};

export default CourseDetail;

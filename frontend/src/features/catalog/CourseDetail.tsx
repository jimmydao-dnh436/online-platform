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

// Same white button as the home page band (`hero-primary` keeps it white in the dark theme).
const HERO_BUTTON = "hero-primary inline-flex items-center justify-center gap-2 rounded-lg bg-white px-5 py-2.5 font-semibold text-[#103e78] hover:bg-blue-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-white focus-visible:ring-offset-2 focus-visible:ring-offset-blue-900 disabled:opacity-60";

const CourseDetail = () => {
  const { slug = "" } = useParams();
  const location = useLocation();
  const toast = useToast();
  const { user, isAuthenticated, isAdmin, isLoading: authLoading } = useAuth();

  const course = useAsync((signal) => getCourse(slug, signal), [slug]);
  const courseId = course.data?.id;

  // Only a signed-in non-admin who does not own the course can have an enrolment; others skip the request.
  const isOwner = isAuthenticated && user?.id === course.data?.instructorId;
  const canEnrol = isAuthenticated && !isAdmin && !isOwner;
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
      <div className="mx-auto w-full max-w-3xl px-4 pt-6 sm:px-6">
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

  // A visitor or a learner not yet enrolled has a single button, which sits on the band without a panel.
  const singleButton = !authLoading && (!isAuthenticated || (canEnrol && !enrolment.loading && !enrolment.error && !enrolled));

  const renderAction = () => {
    if (authLoading || (canEnrol && enrolment.loading)) {
      return <Spinner label="Checking your enrolment" />;
    }
    if (!isAuthenticated) {
      return (
        <Link
          to="/auth/login"
          state={{ from }}
          className={HERO_BUTTON}
        >
          Log in to enrol
        </Link>
      );
    }
    if (isOwner) {
      return (
        <div className="flex flex-wrap items-center gap-3">
          <p className="text-sm font-semibold">You teach this course</p>
          <Link
            to={`/instructor/courses/${data.id}`}
            className="inline-flex items-center justify-center rounded-lg bg-blue-700 px-4 py-2 font-medium text-white hover:bg-blue-800 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 focus-visible:ring-offset-2"
          >
            Edit course
          </Link>
        </div>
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
        <button type="button" disabled={busy} aria-busy={busy || undefined} className={HERO_BUTTON} onClick={() => void runAction(() => enrol(data.id), "You are enrolled.")}>
          {busy && <Spinner size={16} />}
          Enrol
        </button>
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
          <Link to={`/courses/${data.id}/announcements`} className="text-sm font-semibold text-blue-700 underline">Announcements</Link>
          <span className="text-sm text-gray-700">
            {enrolled.status === "COMPLETED" ? "Completed" : `${enrolled.progressPercent}% complete`}
          </span>
        </div>
        {/* Kept apart from the primary action and quiet: leaving is rare. A completed course cannot be left
            (ENROLMENT_COMPLETED), so it is not offered then. */}
        {enrolled.status === "ACTIVE" && !confirmingLeave && (
          <button type="button" className="self-start border-t border-gray-200 pt-2 text-sm text-gray-600 underline hover:text-red-700 focus-visible:outline-2 focus-visible:outline-blue-700" onClick={() => setConfirmingLeave(true)}>
            Leave course
          </button>
        )}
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

  // Totals for the facts card; lessons without a known duration count as zero.
  const totalSeconds = data.sections.reduce(
    (sum, section) => sum + section.lessons.reduce((acc, lesson) => acc + (lesson.durationSeconds ?? 0), 0),
    0,
  );
  const totalDuration = formatDuration(totalSeconds);
  const sectionCount = data.sections.length;

  // Layout idea (same structure as large course sites): a coloured header band with the title and the main
  // action, then two columns: the long content on the left, a sticky facts card on the right.
  return (
    <div>
      <header className="bg-gradient-to-br from-[#0b234c] via-[#143a70] to-[#246d93] text-white">
        <div className="mx-auto w-full max-w-6xl rise px-4 py-10 sm:px-6 sm:py-14">
          <nav aria-label="Breadcrumb" className="text-sm text-blue-100">
            <ol className="flex flex-wrap items-center gap-2">
              <li><Link to="/courses" className="underline hover:text-white">Courses</Link></li>
              {data.categoryName && <li aria-hidden="true">/</li>}
              {data.categoryName && <li>{data.categoryName}</li>}
            </ol>
          </nav>
          <h1 className="mt-4 max-w-3xl text-3xl font-bold leading-tight break-words sm:text-4xl">{data.title}</h1>
          {data.subTitle && <p className="mt-3 max-w-3xl text-lg text-blue-100 break-words">{data.subTitle}</p>}
          {data.instructorName && <p className="mt-3 break-words text-blue-100">Taught by <span className="font-semibold text-white">{data.instructorName}</span></p>}
          <p className="mt-4 flex flex-wrap gap-2 text-sm">
            {data.level && (
              <span className="rounded-full border border-white/30 bg-white/10 px-3 py-1">{LEVEL_LABELS[data.level]}</span>
            )}
            <span className="rounded-full border border-white/30 bg-white/10 px-3 py-1">
              {lessonCount} {lessonCount === 1 ? "lesson" : "lessons"}
            </span>
            {totalDuration && (
              <span className="rounded-full border border-white/30 bg-white/10 px-3 py-1">{totalDuration} in total</span>
            )}
          </p>
          {/* States with more than one button sit on a white panel so text and errors keep their normal contrast. */}
          <div className={singleButton ? "mt-6" : "mt-6 inline-block max-w-full rounded-xl bg-white p-4 text-gray-900 shadow-lg"} aria-live="polite">
            {renderAction()}
          </div>
        </div>
      </header>

      <div className="mx-auto grid w-full max-w-6xl gap-8 px-4 py-10 sm:px-6 lg:grid-cols-[1fr_20rem]">
        <div className="min-w-0 space-y-10">
          {data.description && (
            <section aria-labelledby="about-heading">
              <h2 id="about-heading" className="text-2xl font-bold text-gray-900">About this course</h2>
              {/* Rendered as text (never as HTML): descriptions are instructor-authored. */}
              <p className="mt-3 whitespace-pre-line break-words text-gray-800">{data.description}</p>
            </section>
          )}

          {data.requirements && (
            <section aria-labelledby="requirements-heading">
              <h2 id="requirements-heading" className="text-2xl font-bold text-gray-900">Requirements</h2>
              <p className="mt-3 whitespace-pre-line break-words text-gray-800">{data.requirements}</p>
            </section>
          )}

          <section aria-labelledby="syllabus-heading">
            <h2 id="syllabus-heading" className="text-2xl font-bold text-gray-900">Syllabus</h2>
            {data.sections.length === 0 ? (
              <p className="mt-3 text-gray-700">The instructor has not added any lessons yet.</p>
            ) : (
              <div className="mt-4 divide-y divide-gray-200 overflow-hidden rounded-xl border border-gray-200 bg-white">
                {data.sections.map((section, index) => {
                  const sectionSeconds = section.lessons.reduce((acc, lesson) => acc + (lesson.durationSeconds ?? 0), 0);
                  return (
                    // A native <details> is a keyboard accessible accordion with no extra script; the first module starts open.
                    <details key={section.id} open={index === 0} className="panel-motion group">
                      <summary className="flex cursor-pointer list-none flex-wrap items-baseline justify-between gap-x-4 gap-y-1 px-4 py-4 hover:bg-gray-50 focus-visible:outline-2 focus-visible:outline-offset-[-2px] focus-visible:outline-blue-700">
                        <span className="min-w-0 font-semibold text-gray-900 break-words">
                          <span aria-hidden="true" className="mr-2 inline-block text-gray-500 transition-transform duration-150 ease-in-out group-open:rotate-90">›</span>
                          {section.title}
                        </span>
                        <span className="text-sm text-gray-700">
                          {section.lessons.length} {section.lessons.length === 1 ? "lesson" : "lessons"}
                          {formatDuration(sectionSeconds) && ` · ${formatDuration(sectionSeconds)}`}
                        </span>
                      </summary>
                      <div className="px-4 pb-4">
                        {section.description && (
                          <p className="mb-2 text-sm text-gray-700 break-words">{section.description}</p>
                        )}
                        <ol className="divide-y divide-gray-100">
                          {section.lessons.map((lesson) => (
                            <li key={lesson.id} className="flex flex-wrap items-baseline justify-between gap-x-4 py-2">
                              <span className="min-w-0 break-words text-gray-900">{lesson.title}</span>
                              <span className="text-sm text-gray-700">
                                {CONTENT_TYPE_LABELS[lesson.contentType] ?? lesson.contentType}
                                {formatDuration(lesson.durationSeconds) && ` · ${formatDuration(lesson.durationSeconds)}`}
                              </span>
                            </li>
                          ))}
                        </ol>
                      </div>
                    </details>
                  );
                })}
              </div>
            )}
          </section>
        </div>

        <aside aria-label="Course facts" className="lg:sticky lg:top-24 lg:self-start">
          <div className="overflow-hidden rounded-2xl border border-gray-200 bg-white shadow-sm">
            <Thumbnail
              url={data.thumbnailUrl}
              alt={`Cover image for ${data.title}`}
              seed={data.title}
              className="aspect-video w-full"
            />
            <dl className="divide-y divide-gray-100 text-sm">
              {data.level && (
                <div className="flex justify-between gap-4 px-4 py-3"><dt className="text-gray-600">Level</dt><dd className="font-medium text-gray-900">{LEVEL_LABELS[data.level]}</dd></div>
              )}
              <div className="flex justify-between gap-4 px-4 py-3"><dt className="text-gray-600">Modules</dt><dd className="font-medium text-gray-900">{sectionCount}</dd></div>
              <div className="flex justify-between gap-4 px-4 py-3"><dt className="text-gray-600">Lessons</dt><dd className="font-medium text-gray-900">{lessonCount}</dd></div>
              {totalDuration && (
                <div className="flex justify-between gap-4 px-4 py-3"><dt className="text-gray-600">Total length</dt><dd className="font-medium text-gray-900">{totalDuration}</dd></div>
              )}
              {data.categoryName && (
                <div className="flex justify-between gap-4 px-4 py-3"><dt className="text-gray-600">Category</dt><dd className="font-medium text-gray-900 text-right break-words">{data.categoryName}</dd></div>
              )}
            </dl>
          </div>
        </aside>
      </div>
    </div>
  );
};

export default CourseDetail;

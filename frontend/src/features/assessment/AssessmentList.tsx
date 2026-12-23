import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { Clock3, Play } from "lucide-react";
import Button from "../../components/ui/Button";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatPoints, plural } from "../../lib/format";
import { ASSESSMENT_MODE_LABELS } from "../../lib/labels";
import { listAssessments, startAttempt, type AssessmentSummary } from "../../services/assessmentService";
import { errorMessage } from "../../services/errors";
import { getEnrolment } from "../../services/learningService";
import { cachedAssessmentList, cachedPractice } from "../../services/offlineLearning";
import { useAuth } from "../../useAuth";
import { allAttempts } from "./allAttempts";
import { attemptScoreText } from "./attemptScore";

const AssessmentList = () => {
  const { courseId = "" } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const [page, setPage] = useState(0);
  const [starting, setStarting] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [saved, setSaved] = useState<string[]>([]);
  const [confirming, setConfirming] = useState<AssessmentSummary | null>(null);
  const assessments = useAsync((signal) => user ? cachedAssessmentList(user.id, courseId, page, signal) : listAssessments(courseId, page, signal), [courseId, page, user?.id]);

  // Only enrolled learners may take or download assessments; course staff are never enrolled. If the check itself
  // fails (offline), the actions stay visible and the server decides.
  const enrolment = useAsync((signal) => getEnrolment(courseId, signal), [courseId, user?.id]);
  const notEnrolled = enrolment.data === null || enrolment.data?.status === "DROPPED";

  // The learner's own attempts decide what each card offers. When they cannot be read (offline), the card keeps
  // the neutral "Start or resume" and the server decides.
  const attempts = useAsync((signal) => allAttempts(courseId, signal), [courseId, user?.id]);

  /** Offline practice records are history only: they do not count against the limit (same rule as the server). */
  const progressOf = (item: AssessmentSummary) => {
    const own = (attempts.data ?? []).filter((attempt) => attempt.assessmentId === item.id && !attempt.offlineSync);
    const open = own.find((attempt) => attempt.status === "IN_PROGRESS");
    const latest = own.find((attempt) => attempt.status !== "IN_PROGRESS"); // newest first from the server
    const usedUp = !open && item.maxAttempts !== null && own.length >= item.maxAttempts;
    const action = !attempts.data ? "Start or resume" : open ? "Resume" : latest ? "Start new attempt" : "Start";
    return { used: own.length, open, latest, usedUp, action };
  };

  const begin = async (item: AssessmentSummary) => {
    const { id } = item;
    setStarting(id);
    setActionError(null);
    try {
      const attempt = await startAttempt(id);
      navigate(`/attempts/${attempt.attemptId}`, { state: { maxAttempts: item.maxAttempts } });
    } catch (error) {
      setActionError(errorMessage(error));
      // The server knows better (for example the limit was reached on another device): read the attempts again.
      attempts.reload();
    } finally {
      setStarting(null);
    }
  };

  return (
    <div className="page-shell space-y-7">
      <div>
        <Link to={`/learn/${courseId}`} className="text-sm font-medium text-blue-800 hover:underline">← Back to course</Link>
        <p className="mt-4 text-sm font-semibold uppercase tracking-widest text-blue-700">Practice and check your progress</p>
        <h1 className="mt-1 text-3xl font-bold text-slate-950">Assessments</h1>
        <p className="mt-2 max-w-2xl text-slate-600">Choose an assessment when you are ready. A timed assessment starts only after you confirm.</p>
        <Link to={`/results?courseId=${encodeURIComponent(courseId)}`} className="mt-3 inline-block text-sm font-semibold text-blue-800 underline">Your results for this course</Link>
      </div>

      {actionError && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-red-800">{actionError}</div>}
      {notEnrolled && <p className="rounded-xl bg-blue-50 p-4 text-blue-900">Only learners enrolled in this course can take these assessments. Course staff manage them from the <Link to={`/instructor/courses/${courseId}/assessments`} className="font-semibold underline">instructor area</Link>.</p>}
      {assessments.loading && <Spinner label="Loading assessments" />}
      {assessments.error !== undefined && <ErrorMessage error={assessments.error} onRetry={assessments.reload} />}
      {assessments.data && assessments.data.content.length === 0 && (
        <EmptyState title="No assessments yet" description="Your instructor has not published an assessment for this course." />
      )}
      {assessments.data && assessments.data.content.length > 0 && (
        <div className="grid gap-4 md:grid-cols-2">
          {assessments.data.content.map((item) => {
            const { used, open, latest, usedUp, action } = progressOf(item);
            return (
            <article key={item.id} className="surface-card flex flex-col gap-4 p-6">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className={`rounded-full px-3 py-1 text-xs font-bold ${item.mode === "PRACTICE" ? "bg-teal-50 text-teal-800" : "bg-amber-50 text-amber-900"}`}>
                  {ASSESSMENT_MODE_LABELS[item.mode]}
                </span>
                <span className="text-sm text-slate-600">{formatPoints(item.totalPoints)}</span>
              </div>
              <div className="flex-1">
                <h2 className="text-xl font-bold text-slate-950">{item.title}</h2>
                {item.description && <p className="mt-2 text-sm leading-6 text-slate-600">{item.description}</p>}
              </div>
              <div className="flex flex-wrap gap-4 text-sm text-slate-600">
                <span className="inline-flex items-center gap-1"><Clock3 size={16} aria-hidden="true" />{item.timeLimitMinutes ? plural(item.timeLimitMinutes, "minute") : "No time limit"}</span>
                <span>
                  {!item.maxAttempts
                    ? "Unlimited attempts"
                    : attempts.data
                      ? `${used} of ${plural(item.maxAttempts, "attempt")} used`
                      : plural(item.maxAttempts, "attempt")}
                </span>
              </div>
              {!notEnrolled && latest && (
                <p className="flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-900">
                  <span className="font-semibold">Latest: {attemptScoreText(latest)}</span>
                  <Link to={`/attempts/${latest.attemptId}/result`} state={{ maxAttempts: item.maxAttempts }} aria-label={`View result of ${item.title}`} className="font-semibold text-blue-800 underline hover:text-blue-950">View result</Link>
                </p>
              )}
              {!notEnrolled && usedUp && <p className="rounded-lg bg-gray-100 px-4 py-2 text-center text-sm font-semibold text-gray-800">No attempts left</p>}
              {!notEnrolled && !usedUp && <Button loading={starting === item.id} disabled={enrolment.loading || attempts.loading} aria-label={`${action}: ${item.title}`} onClick={() => { if (!open && (item.timeLimitMinutes || item.maxAttempts)) setConfirming(item); else void begin(item); }} className="w-full sm:w-auto">
                <Play size={16} aria-hidden="true" /> {action}
              </Button>}
              {!notEnrolled && item.mode === "PRACTICE" && user && <div className="flex flex-wrap items-center gap-3"><button type="button" className="text-sm font-semibold text-blue-800 underline hover:text-blue-950" onClick={() => { void import("./OfflinePracticePage"); /* Preload the lazy route chunk so the service worker caches it while online. */ void cachedPractice(user.id, item.id).then(() => setSaved((old) => [...old, item.id])).catch((error) => setActionError(errorMessage(error))); }}>Save practice offline</button><Link to={`/offline/practice/${item.id}`} className="text-sm font-semibold text-teal-800 underline hover:text-teal-950">Practise offline →</Link>{saved.includes(item.id) && <span role="status" className="text-sm text-teal-800">Saved on this device</span>}</div>}
            </article>
            );
          })}
        </div>
      )}
      {assessments.data && assessments.data.page.totalPages > 1 && (
        <Pagination page={assessments.data.page} onChange={setPage} />
      )}
      {confirming && (
        <ConfirmDialog open title={`Start “${confirming.title}”?`} confirmLabel="Start"
          onCancel={() => setConfirming(null)}
          onConfirm={() => { const item = confirming; setConfirming(null); void begin(item); }}>
          <ul className="list-disc space-y-1 pl-5">
            {confirming.timeLimitMinutes && <li>Time limit: {plural(confirming.timeLimitMinutes, "minute")}. The timer starts now and keeps running if you leave the page.</li>}
            {confirming.maxAttempts && <li>Attempts allowed: {confirming.maxAttempts}.</li>}
          </ul>
          <p className="mt-2">If you already have an unfinished attempt, it reopens and no new attempt is used.</p>
        </ConfirmDialog>
      )}
    </div>
  );
};

export default AssessmentList;

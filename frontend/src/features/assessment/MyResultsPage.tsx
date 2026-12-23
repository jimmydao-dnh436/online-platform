import { useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatDateTime, formatScore, plural } from "../../lib/format";
import { ASSESSMENT_MODE_LABELS, ATTEMPT_STATUS_LABELS } from "../../lib/labels";
import { listMyAttempts, startAttempt, type MyAttempt } from "../../services/assessmentService";

const PAGE_SIZE = 20;
const LINK = "rounded text-sm font-semibold text-blue-800 underline hover:text-blue-950";

/** Every attempt of the learner (optionally of one course), needed to count the attempts used across pages. */
const allAttempts = async (courseId: string | undefined, signal: AbortSignal): Promise<MyAttempt[]> => {
  const all: MyAttempt[] = [];
  for (let page = 0; ; page++) {
    const result = await listMyAttempts({ courseId, page, size: 50 }, signal);
    all.push(...result.content);
    if (page + 1 >= result.page.totalPages) return all;
  }
};

const scoreText = (item: MyAttempt): string => {
  if (item.offlineSync) return "No official score";
  if (item.status === "IN_PROGRESS" || item.score === null) return "No score yet";
  const score = formatScore(item.score, item.maxPoints);
  return item.status === "SUBMITTED" ? `${score} so far` : score;
};

const MyResultsPage = () => {
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const courseId = params.get("courseId") ?? undefined;
  const parsedPage = Number.parseInt(params.get("page") ?? "", 10);
  const page = Number.isFinite(parsedPage) && parsedPage > 0 ? parsedPage : 0;
  const [retaking, setRetaking] = useState<MyAttempt | null>(null);

  const history = useAsync((signal) => listMyAttempts({ courseId, page, size: PAGE_SIZE }, signal), [courseId, page]);
  const rows = history.data?.content ?? [];
  // One page is usually the whole history. Only a longer one with attempt limits has to be read in full.
  const paged = (history.data?.page.totalPages ?? 0) > 1 && rows.some((item) => item.maxAttempts !== null);
  const full = useAsync((signal) => (paged ? allAttempts(courseId, signal) : Promise.resolve(null)), [courseId, paged]);
  const known = paged ? full.data : rows;

  // Offline practice records are history only: they do not count against the limit (same rule as the server).
  const online = (assessmentId: string) => (known ?? []).filter((item) => item.assessmentId === assessmentId && !item.offlineSync);
  // Offered once per assessment, on its newest attempt, when none is open and the limit is not used up.
  const canRetake = (item: MyAttempt) => {
    const attempts = online(item.assessmentId);
    return attempts[0]?.attemptId === item.attemptId && item.status !== "IN_PROGRESS" && (item.maxAttempts === null || attempts.length < item.maxAttempts);
  };

  const retake = async (item: MyAttempt) => {
    const attempt = await startAttempt(item.assessmentId);
    navigate(`/attempts/${attempt.attemptId}`, { state: { maxAttempts: item.maxAttempts } });
  };

  const selectPage = (next: number) => {
    const copy = new URLSearchParams(params);
    if (next > 0) copy.set("page", String(next));
    else copy.delete("page");
    setParams(copy);
  };

  return (
    <div className="page-shell max-w-4xl space-y-6">
      <header>
        <Link to="/learn" className="text-sm font-medium text-blue-800 hover:underline">← My learning</Link>
        <h1 className="mt-3 text-3xl font-bold text-slate-950">My results</h1>
        <p className="mt-2 text-slate-600">Your assessment attempts, newest first.</p>
        {courseId && (
          <p className="mt-2 text-sm text-slate-700">
            Showing {rows[0]?.courseTitle ? `“${rows[0].courseTitle}”` : "one course"}. <Link to="/results" className={LINK}>Show all courses</Link>
          </p>
        )}
      </header>

      {history.loading && <Spinner label="Loading your results" />}
      {history.error !== undefined && <ErrorMessage error={history.error} onRetry={history.reload} />}
      {full.error !== undefined && <ErrorMessage error={full.error} onRetry={full.reload} />}
      {history.data && rows.length === 0 && (
        <EmptyState title="No attempts yet" description="Assessments you start appear here." action={<Link to="/learn" className={LINK}>Go to my learning</Link>} />
      )}
      {rows.length > 0 && (
        <ul className="space-y-3">
          {rows.map((item) => {
            const course = item.courseTitle ?? "Course no longer available";
            const submitted = item.status !== "IN_PROGRESS";
            return (
              <li key={item.attemptId} className="surface-card space-y-2 p-5">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0">
                    <h2 className="text-lg font-bold text-slate-950 break-words">{item.assessmentTitle}</h2>
                    <Link to={`/results?courseId=${encodeURIComponent(item.courseId)}`} className="text-sm text-slate-600 hover:underline">{course}</Link>
                  </div>
                  <p className="font-semibold text-slate-900">{scoreText(item)}</p>
                </div>
                <p className="text-sm text-slate-600">
                  {ASSESSMENT_MODE_LABELS[item.type]} · {item.offlineSync ? "Practised offline" : ATTEMPT_STATUS_LABELS[item.status]}
                  {" · "}{submitted ? `Submitted ${formatDateTime(item.submittedAt)}` : `Started ${formatDateTime(item.startedAt)}`}
                </p>
                {item.maxAttempts !== null && known && canRetake(item) && (
                  <p className="text-sm text-slate-600">{online(item.assessmentId).length} of {plural(item.maxAttempts, "attempt")} used</p>
                )}
                <div className="flex flex-wrap items-center gap-4">
                  {!item.offlineSync && submitted && (
                    <Link className={LINK} to={`/attempts/${item.attemptId}/result`} state={{ maxAttempts: item.maxAttempts }} aria-label={`View result of ${item.assessmentTitle}`}>View result</Link>
                  )}
                  {!submitted && (
                    <Link className={LINK} to={`/attempts/${item.attemptId}`} state={{ maxAttempts: item.maxAttempts }} aria-label={`Resume ${item.assessmentTitle}`}>Resume</Link>
                  )}
                  {known && canRetake(item) && (
                    <Button variant="secondary" size="sm" aria-label={`Retake ${item.assessmentTitle}`} onClick={() => setRetaking(item)}>Retake</Button>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
      {history.data && <Pagination page={history.data.page} onChange={selectPage} />}

      {retaking && (
        <ConfirmDialog open title={`Start “${retaking.assessmentTitle}” again?`} confirmLabel="Start"
          onCancel={() => setRetaking(null)} onConfirm={() => retake(retaking)}>
          <p>A new attempt begins. If this assessment is timed, the timer starts now and keeps running if you leave the page.</p>
          {retaking.maxAttempts !== null && <p className="mt-2">Attempts used: {online(retaking.assessmentId).length} of {retaking.maxAttempts}.</p>}
        </ConfirmDialog>
      )}
    </div>
  );
};

export default MyResultsPage;

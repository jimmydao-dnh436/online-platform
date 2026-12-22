import { useCallback, useEffect, useRef, useState } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatCountdown, formatPoints, plural } from "../../lib/format";
import { getAttempt, parseOptions, submitAttempt, type AttemptDetail } from "../../services/assessmentService";
import { ApiError, errorMessage, isCode } from "../../services/errors";
import { useAuth } from "../../useAuth";
import { readAttemptState } from "./attemptState";
import { useAttemptDraft, type ClosedReason, type SaveStatus } from "./useAttemptDraft";

const SAVE_LABEL: Record<SaveStatus, string> = {
  saved: "Saved",
  saving: "Saving…",
  offline: "Offline, not saved yet",
  failed: "Not saved yet",
};

const CLOSED_MESSAGE: Record<ClosedReason, string> = {
  expired: "The time limit has ended and the server no longer accepts answers. The answers saved before the deadline are submitted automatically; later changes are not included.",
  submitted: "This attempt has already been submitted, for example from another tab or device. Changes made here after that are not included.",
};

// An auto-submit is repeated only for failures that can pass: no connection, rate limit, lock conflict or server error.
const canRetry = (error: unknown) =>
  error instanceof ApiError && (error.status === 0 || error.status === 409 || error.status === 429 || error.status >= 500);

const AttemptForm = ({ data, storageKey }: { data: AttemptDetail; storageKey: string }) => {
  const { attemptId, deadlineAt } = data;
  const navigate = useNavigate();
  // The raw value is stable between renders, so it can be a dependency of `submit`.
  const navState: unknown = useLocation().state;
  const state = readAttemptState(navState);
  const [confirming, setConfirming] = useState(false);
  const { answers, setAnswer, status, closed, close, clockOffset, serverNow, save, snapshot, setPaused, finish } = useAttemptDraft(data, storageKey);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [now, setNow] = useState(0);
  const busy = useRef(false);
  const autoStopped = useRef(false);

  useEffect(() => {
    const initial = window.setTimeout(() => setNow(Date.now()), 0);
    const timer = window.setInterval(() => setNow(Date.now()), 1_000);
    return () => { window.clearTimeout(initial); window.clearInterval(timer); };
  }, []);

  const remaining = deadlineAt && now > 0 ? Math.max(0, Math.ceil((Date.parse(deadlineAt) - (now + clockOffset)) / 1000)) : null;
  const due = remaining === 0 && closed === null;
  const total = data.questions.length;
  const answered = data.questions.filter((q) => (answers[q.id] ?? "").trim() !== "").length;
  // The clock itself is not announced every second; this sentence changes only when a threshold is passed.
  const warning = closed !== null || remaining === null || remaining === 0 || remaining > 300
    ? ""
    : remaining > 60 ? "Less than 5 minutes left." : "Less than 1 minute left.";

  const submit = useCallback(async (auto: boolean) => {
    if (busy.current) return;
    busy.current = true;
    setPaused(true);
    if (!auto) { setSubmitting(true); setError(null); }
    try {
      // Saving first detects answers changed elsewhere and refreshes the server clock.
      const saved = await save();
      if (saved === "closed") return;
      // The device clock ran ahead: the server still has time, so keep the attempt open.
      if (auto && deadlineAt && Date.parse(deadlineAt) - serverNow() > 1_000) return;
      if (!auto && saved === "changed") {
        setError("Some answers were changed in another tab or on another device. Check them, then submit again.");
        return;
      }
      await submitAttempt(attemptId, snapshot());
      finish();
      navigate(`/attempts/${attemptId}/result`, { replace: true, state: navState });
    } catch (err) {
      if (isCode(err, "ATTEMPT_EXPIRED")) close("expired");
      else if (isCode(err, "ATTEMPT_NOT_IN_PROGRESS")) close("submitted");
      else {
        if (auto && !canRetry(err)) autoStopped.current = true;
        setError(isCode(err, "INVALID_QUESTION") || isCode(err, "DUPLICATE_QUESTION_ANSWER")
          ? "The questions in this activity changed. Reload the page and try again."
          : errorMessage(err));
      }
    } finally {
      busy.current = false;
      setPaused(false);
      if (!auto) setSubmitting(false);
    }
  }, [attemptId, deadlineAt, close, finish, navigate, navState, save, serverNow, setPaused, snapshot]);

  // At zero the answers are sent without a click; the page locks only when the server refuses them.
  useEffect(() => {
    if (!due) return;
    const run = () => { if (!autoStopped.current) void submit(true); };
    const first = window.setTimeout(run, 0);
    const retry = window.setInterval(run, 3_000);
    return () => { window.clearTimeout(first); window.clearInterval(retry); };
  }, [due, submit]);

  return (
    <div className="page-shell max-w-3xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link to={state.courseId ? `/learn/${state.courseId}/assessments` : "/learn"} className="text-sm font-medium text-blue-800 hover:underline">← {state.courseId ? "Back to assessments" : "My learning"}</Link>
        <div className="flex flex-wrap items-center gap-3">
          {closed === null && <p role="status" className={`text-sm font-medium ${status === "offline" || status === "failed" ? "text-amber-800" : "text-slate-600"}`}>{SAVE_LABEL[status]}</p>}
          {remaining !== null && closed === null && <span role="timer" className={`rounded-full px-4 py-2 text-sm font-bold ${remaining < 60 ? "bg-red-50 text-red-800" : "bg-blue-50 text-blue-800"}`}>Time left: {formatCountdown(remaining)}</span>}
        </div>
      </div>
      <header>
        <p className="text-sm font-semibold uppercase tracking-widest text-blue-700">Assessment</p>
        <h1 className="mt-1 text-3xl font-bold text-slate-950 break-words">{state.title ?? "Your answers"}</h1>
        <p className="mt-2 text-slate-600">Your answers are saved as you work, so you can reopen this attempt later. Check each response before you submit.</p>
      </header>
      <p aria-live="assertive" className={warning ? "rounded-xl border border-amber-200 bg-amber-50 p-4 text-amber-900" : "sr-only"}>{warning}</p>
      {due && <div role="alert" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-amber-900">Time is up. Submitting your answers now; keep this page open.</div>}
      {closed && (
        <div role="alert" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-amber-900">
          <p>{CLOSED_MESSAGE[closed]}</p>
          <Link className="mt-2 inline-block font-semibold underline" to={`/attempts/${attemptId}/result`} state={state}>View result</Link>
        </div>
      )}
      {error && !closed && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-red-800">{error}</div>}
      <div className="space-y-5">
        {data.questions.map((q, index) => {
          const options = parseOptions(q.optionsJson);
          return (
            <fieldset key={q.id} className="surface-card p-5 sm:p-6" disabled={closed !== null || submitting}>
              <legend className="px-1 text-base font-bold text-slate-950">{index + 1}. {q.content} <span className="font-normal text-slate-500">({formatPoints(q.points)})</span></legend>
              {q.questionType === "MULTIPLE_CHOICE" ? (
                <div className="mt-4 space-y-2">
                  {options.map((option, optionIndex) => (
                    <label key={`${q.id}-${optionIndex}`} className="flex cursor-pointer items-start gap-3 rounded-xl border border-slate-200 p-3 hover:bg-blue-50 has-[:checked]:border-blue-600 has-[:checked]:bg-blue-50">
                      <input type="radio" name={`question-${q.id}`} value={option} checked={answers[q.id] === option} onChange={() => setAnswer(q.id, option)} className="mt-1 accent-blue-700" />
                      <span>{option}</span>
                    </label>
                  ))}
                  {options.length === 0 && <p className="text-sm text-amber-800">No answer choices are available. Contact your instructor.</p>}
                </div>
              ) : (
                <textarea aria-label={`Answer to question ${index + 1}`} rows={6} maxLength={20_000} value={answers[q.id] ?? ""} onChange={(event) => setAnswer(q.id, event.target.value)} className="mt-4 w-full rounded-xl border border-slate-300 p-3 text-base focus-visible:outline-2 focus-visible:outline-blue-700" placeholder="Write your answer here" />
              )}
            </fieldset>
          );
        })}
      </div>
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-white p-5 shadow-sm">
        <p className="text-sm text-slate-600">Answered {answered} of {plural(total, "question")}</p>
        <Button loading={submitting} disabled={closed !== null} onClick={() => setConfirming(true)}>Submit assessment</Button>
      </div>
      {/* Closes by itself when the time runs out, so the automatic submit is never left behind a dialog. */}
      <ConfirmDialog open={confirming && closed === null && !due} title="Submit your answers?" confirmLabel="Submit now"
        onCancel={() => setConfirming(false)}
        onConfirm={() => { setConfirming(false); void submit(false); }}>
        <p>You answered {answered} of {plural(total, "question")}.{answered < total ? " Unanswered questions are submitted empty." : ""}</p>
        <p className="mt-2">You cannot change your answers after submitting.</p>
      </ConfirmDialog>
    </div>
  );
};

const AttemptPage = () => {
  const { attemptId = "" } = useParams();
  const { user } = useAuth();
  const navState: unknown = useLocation().state;
  const attempt = useAsync((signal) => getAttempt(attemptId, signal), [attemptId]);
  const data = attempt.data;

  if (attempt.loading) return <div className="page-shell"><Spinner label="Opening assessment" /></div>;
  if (attempt.error || !data) return <div className="page-shell"><ErrorMessage error={attempt.error} onRetry={attempt.reload} /></div>;
  if (data.status !== "IN_PROGRESS") return (
    <div className="page-shell surface-card p-8">
      <h1 className="text-2xl font-bold">This attempt has been submitted</h1>
      <Link className="mt-4 inline-block text-blue-800 underline" to={`/attempts/${attemptId}/result`} state={navState}>View result</Link>
    </div>
  );

  return <AttemptForm key={data.attemptId} data={data} storageKey={`assessment-draft:${user?.id ?? "guest"}:${attemptId}`} />;
};

export default AttemptPage;

import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { getAttempt, parseOptions, submitAttempt } from "../../services/assessmentService";
import { errorMessage } from "../../services/errors";
import { useAuth } from "../../useAuth";

const AttemptPage = () => {
  const { attemptId = "" } = useParams();
  const { user } = useAuth();
  const navigate = useNavigate();
  const attempt = useAsync((signal) => getAttempt(attemptId, signal), [attemptId]);
  const storageKey = `assessment-draft:${user?.id ?? "guest"}:${attemptId}`;
  const [answers, setAnswers] = useState<Record<string, string>>(() => {
    try { return JSON.parse(sessionStorage.getItem(storageKey) ?? "{}") as Record<string, string>; }
    catch { return {}; }
  });
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [now, setNow] = useState(0);

  // Session-only draft: a reload in the same browser tab keeps answers. Logout clears it.
  useEffect(() => {
    sessionStorage.setItem(storageKey, JSON.stringify(answers));
  }, [answers, storageKey]);
  useEffect(() => {
    const initial = window.setTimeout(() => setNow(Date.now()), 0);
    const timer = window.setInterval(() => setNow(Date.now()), 1_000);
    return () => { window.clearTimeout(initial); window.clearInterval(timer); };
  }, []);

  const data = attempt.data;
  const remaining = data?.deadlineAt && now > 0 ? Math.max(0, Math.ceil((Date.parse(data.deadlineAt) - now) / 1000)) : null;
  const expired = remaining === 0;

  const submit = async () => {
    if (!data) return;
    setSubmitting(true);
    setError(null);
    try {
      await submitAttempt(attemptId, data.questions.map((q) => ({ questionId: q.id, answerText: answers[q.id] ?? q.savedAnswer ?? "" })));
      sessionStorage.removeItem(storageKey);
      navigate(`/attempts/${attemptId}/result`, { replace: true });
    } catch (err) {
      setError(errorMessage(err));
    } finally {
      setSubmitting(false);
    }
  };

  if (attempt.loading) return <div className="page-shell"><Spinner label="Opening assessment" /></div>;
  if (attempt.error || !data) return <div className="page-shell"><ErrorMessage error={attempt.error} onRetry={attempt.reload} /></div>;
  if (data.status !== "IN_PROGRESS") return (
    <div className="page-shell surface-card p-8">
      <h1 className="text-2xl font-bold">This attempt has been submitted</h1>
      <Link className="mt-4 inline-block text-blue-800 underline" to={`/attempts/${attemptId}/result`}>View result</Link>
    </div>
  );

  return (
    <div className="page-shell max-w-3xl space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <Link to={`/learn`} className="text-sm font-medium text-blue-800 hover:underline">← My learning</Link>
        {remaining !== null && <span role="timer" className={`rounded-full px-4 py-2 text-sm font-bold ${remaining < 60 ? "bg-red-50 text-red-800" : "bg-blue-50 text-blue-800"}`}>Time left: {Math.floor(remaining / 60)}:{String(remaining % 60).padStart(2, "0")}</span>}
      </div>
      <header>
        <p className="text-sm font-semibold uppercase tracking-widest text-blue-700">Assessment</p>
        <h1 className="mt-1 text-3xl font-bold text-slate-950">Your answers</h1>
        <p className="mt-2 text-slate-600">Your draft stays in this browser tab until you submit. Check each response before finishing.</p>
      </header>
      {expired && <div role="alert" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-amber-900">The time limit has ended. This attempt can no longer be submitted.</div>}
      {error && <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-red-800">{error}</div>}
      <div className="space-y-5">
        {data.questions.map((q, index) => {
          const options = parseOptions(q.optionsJson);
          return (
            <fieldset key={q.id} className="surface-card p-5 sm:p-6" disabled={expired || submitting}>
              <legend className="px-1 text-base font-bold text-slate-950">{index + 1}. {q.content} <span className="font-normal text-slate-500">({q.points} points)</span></legend>
              {q.questionType === "MULTIPLE_CHOICE" ? (
                <div className="mt-4 space-y-2">
                  {options.map((option, optionIndex) => (
                    <label key={`${q.id}-${optionIndex}`} className="flex cursor-pointer items-start gap-3 rounded-xl border border-slate-200 p-3 hover:bg-blue-50 has-[:checked]:border-blue-600 has-[:checked]:bg-blue-50">
                      <input type="radio" name={`question-${q.id}`} value={option} checked={(answers[q.id] ?? q.savedAnswer ?? "") === option} onChange={() => setAnswers((old) => ({ ...old, [q.id]: option }))} className="mt-1 accent-blue-700" />
                      <span>{option}</span>
                    </label>
                  ))}
                  {options.length === 0 && <p className="text-sm text-amber-800">No answer choices are available. Contact your instructor.</p>}
                </div>
              ) : (
                <textarea aria-label={`Answer to question ${index + 1}`} rows={6} maxLength={20_000} value={answers[q.id] ?? q.savedAnswer ?? ""} onChange={(event) => setAnswers((old) => ({ ...old, [q.id]: event.target.value }))} className="mt-4 w-full rounded-xl border border-slate-300 p-3 text-base focus-visible:outline-2 focus-visible:outline-blue-700" placeholder="Write your answer here" />
              )}
            </fieldset>
          );
        })}
      </div>
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl bg-white p-5 shadow-sm">
        <p className="text-sm text-slate-600">{data.questions.length} question{data.questions.length === 1 ? "" : "s"}</p>
        <Button loading={submitting} disabled={expired} onClick={() => void submit()}>Submit assessment</Button>
      </div>
    </div>
  );
};

export default AttemptPage;

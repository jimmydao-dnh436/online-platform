import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatNumber, formatScore } from "../../lib/format";
import { getGrading, gradeAttempt } from "../../services/assessmentService";
import { errorMessage } from "../../services/errors";

const GradingPage = () => {
  const { attemptId = "" } = useParams();
  const result = useAsync((signal) => getGrading(attemptId, signal), [attemptId]);
  const [grades, setGrades] = useState<Record<string, { points: string; feedback: string }>>({});
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [saved, setSaved] = useState(false);

  const submit = async () => {
    if (!result.data) return;
    const essay = result.data.details.filter((q) => q.questionType === "ESSAY");
    if (essay.some((q) => { const value = grades[q.questionId]?.points ?? q.earnedPoints; return value === "" || value == null || !Number.isFinite(Number(value)) || Number(value) < 0 || Number(value) > q.maxPoints; })) { setError("Enter valid points for every essay question."); return; }
    setBusy(true); setError(null); setSaved(false);
    try {
      await gradeAttempt(attemptId, essay.map((q) => ({ questionId: q.questionId, earnedPoints: Number(grades[q.questionId]?.points ?? q.earnedPoints ?? 0), instructorFeedback: grades[q.questionId]?.feedback ?? q.instructorFeedback ?? "" })));
      setSaved(true); result.reload();
    } catch (err) { setError(errorMessage(err)); }
    finally { setBusy(false); }
  };

  if (result.loading && !result.data) return <div className="page-shell"><Spinner label="Loading attempt" /></div>;
  if (result.error || !result.data) return <div className="page-shell"><ErrorMessage error={result.error} onRetry={result.reload} /></div>;
  const data = result.data;
  if (data.status === "IN_PROGRESS") return <div className="page-shell max-w-3xl space-y-4">
    <Link to={`/instructor/assessments/${data.assessmentId}`} className="text-sm font-medium text-blue-800 hover:underline">← Assessment</Link>
    <section className="surface-card p-6"><h1 className="text-2xl font-bold">This attempt is still in progress</h1><p className="mt-2 text-slate-600">It can be graded after the learner submits it or the time limit ends.</p></section>
  </div>;
  return <div className="page-shell max-w-3xl space-y-6">
    <Link to={`/instructor/assessments/${data.assessmentId}`} className="text-sm font-medium text-blue-800 hover:underline">← Assessment</Link>
    <header><p className="text-sm font-semibold uppercase tracking-widest text-blue-700">Instructor review</p><h1 className="mt-1 text-3xl font-bold">Grade attempt</h1><p className="mt-2 text-slate-600">{data.status === "SUBMITTED" ? `Waiting for essay grading · Partial score: ${formatScore(data.totalScore ?? 0, data.maxPoints)} (essays not graded)` : `Graded · Final score: ${formatScore(data.totalScore ?? 0, data.maxPoints)}`}</p></header>
    {error && <div role="alert" className="rounded-xl bg-red-50 p-4 text-red-800">{error}</div>}
    {saved && <div role="status" className="rounded-xl bg-teal-50 p-4 text-teal-800">Grades saved.</div>}
    {data.details.map((q, index) => <section key={q.questionId} className="surface-card p-5"><h2 className="font-bold">{index + 1}. {q.content}</h2><p className="mt-3 whitespace-pre-wrap rounded-xl bg-slate-50 p-3 text-sm"><strong>Learner’s answer:</strong> {q.studentAnswer || "No answer"}</p>{q.questionType === "ESSAY" ? <div className="mt-4 grid gap-3 sm:grid-cols-[8rem_1fr]"><label className="text-sm font-medium">Points (out of {formatNumber(q.maxPoints)})<input type="number" min="0" max={q.maxPoints} step="0.01" className="mt-1 w-full rounded-xl border border-slate-300 p-2" value={grades[q.questionId]?.points ?? String(q.earnedPoints ?? "")} onChange={(e) => setGrades((old) => ({ ...old, [q.questionId]: { points: e.target.value, feedback: old[q.questionId]?.feedback ?? q.instructorFeedback ?? "" } }))} /></label><label className="text-sm font-medium">Feedback<textarea rows={3} maxLength={5000} className="mt-1 w-full rounded-xl border border-slate-300 p-2" value={grades[q.questionId]?.feedback ?? q.instructorFeedback ?? ""} onChange={(e) => setGrades((old) => ({ ...old, [q.questionId]: { points: old[q.questionId]?.points ?? String(q.earnedPoints ?? ""), feedback: e.target.value } }))} /></label></div> : <p className="mt-2 text-sm text-slate-600">Automatically scored: {formatScore(q.earnedPoints ?? 0, q.maxPoints)}</p>}</section>)}
    {data.details.some((q) => q.questionType === "ESSAY") && <Button loading={busy} onClick={() => void submit()}>Save essay grades</Button>}
  </div>;
};

export default GradingPage;

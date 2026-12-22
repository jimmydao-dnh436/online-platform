import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { parseOptions } from "../../services/assessmentService";
import { cachedPractice, queuePractice, syncPractice } from "../../services/offlineLearning";
import { errorMessage } from "../../services/errors";
import { useAuth } from "../../useAuth";

// Same rule as the server's scoring: surrounding spaces and letter case are ignored.
const sameAnswer = (given: string | undefined, key: string | null) =>
  given !== undefined && key !== null && given.trim().toLowerCase() === key.trim().toLowerCase();

const OfflinePracticePage = () => {
  const { assessmentId = "" } = useParams();
  const { user } = useAuth();
  const practice = useAsync((signal) => user ? cachedPractice(user.id, assessmentId, signal) : Promise.reject(new Error("Please log in.")), [assessmentId, user?.id]);
  const [startedAt, setStartedAt] = useState<string | null>(null);
  const [answers, setAnswers] = useState<Record<string, string>>({});
  const [finished, setFinished] = useState(false);
  const [saved, setSaved] = useState(false);
  const [score, setScore] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  const submit = async () => {
    if (!user || !practice.data || !startedAt) return;
    const questions = practice.data.questions;
    const hasEssay = questions.some((q) => q.questionType === "ESSAY");
    const points = questions.reduce((sum, q) => sum + (q.questionType === "MULTIPLE_CHOICE" && sameAnswer(answers[q.id], q.correctAnswer) ? q.points : 0), 0);
    try {
      await queuePractice({ userId: user.id, localAttemptId: crypto.randomUUID(), assessmentId, score: hasEssay ? null : points, startedAt, completedAt: new Date().toISOString() });
      setScore(hasEssay ? null : points);
      setFinished(true);
      if (navigator.onLine) {
        const count = await syncPractice(user.id);
        setSaved(count > 0);
      }
    } catch (err) { setError(errorMessage(err)); }
  };

  if (practice.loading) return <div className="page-shell"><Spinner label="Opening saved practice" /></div>;
  if (practice.error || !practice.data) return <div className="page-shell"><ErrorMessage error={practice.error} onRetry={practice.reload} /></div>;
  const data = practice.data;
  return <div className="page-shell max-w-3xl space-y-6">
    <Link to={`/learn/${data.courseId}/assessments`} className="text-sm font-semibold text-blue-800 hover:underline">← Course assessments</Link>
    <header><p className="text-sm font-bold uppercase tracking-widest text-blue-700">Offline practice</p><h1 className="mt-2 text-3xl font-bold">{data.title}</h1><p className="mt-2 text-slate-600">This is self-practice, checked on this device. The score is for you only: it is not an official grade. Only a record that you practised is synced to your account.</p></header>
    {error && <p role="alert" className="rounded-xl bg-red-50 p-4 text-red-800">{error}</p>}
    {!startedAt && <section className="surface-card p-6"><p className="mb-4 text-slate-700">Ready to begin? You can work without a connection after saving this activity.</p><Button onClick={() => setStartedAt(new Date().toISOString())}>Start practice</Button></section>}
    {startedAt && <div className="space-y-4">{data.questions.map((q, index) => <fieldset key={q.id} className="surface-card p-5" disabled={finished}><legend className="px-1 font-bold">{index + 1}. {q.content}</legend>{q.questionType === "MULTIPLE_CHOICE" ? <div className="mt-3 space-y-2">{parseOptions(q.optionsJson).map((option) => <label key={option} className="flex gap-3 rounded-xl border border-slate-200 p-3 hover:bg-blue-50"><input type="radio" name={q.id} value={option} checked={answers[q.id] === option} onChange={() => setAnswers((old) => ({ ...old, [q.id]: option }))} /><span>{option}</span></label>)}</div> : <textarea className="mt-3 w-full rounded-xl border border-slate-300 p-3" rows={5} aria-label={`Answer to question ${index + 1}`} value={answers[q.id] ?? ""} onChange={(event) => setAnswers((old) => ({ ...old, [q.id]: event.target.value }))} />}{finished && <div className="mt-4 rounded-xl bg-teal-50 p-3 text-sm text-teal-950"><strong>Suggested answer:</strong> {q.correctAnswer ?? "Review with your instructor"}{q.explanation && <p className="mt-1">{q.explanation}</p>}</div>}</fieldset>)}</div>}
    {startedAt && !finished && <Button onClick={() => void submit()}>Finish and save practice</Button>}
    {finished && <div role="status" className="rounded-xl border border-teal-200 bg-teal-50 p-5 text-teal-950"><p className="font-bold">{score === null ? "Practice finished. Compare your essay answers with the suggestions above." : `Score: ${score} / ${data.questions.reduce((sum, q) => sum + q.points, 0)} points`}</p><p className="mt-1 text-sm">{saved ? "Your practice record is synced to your account. No official grade was recorded." : "Your practice record is saved on this device and will sync when you reconnect. No official grade is recorded."}</p></div>}
  </div>;
};

export default OfflinePracticePage;

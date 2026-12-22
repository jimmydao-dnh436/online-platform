import { useState, type FormEvent } from "react";
import { Link, useParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { addQuestion, getAuthoring, listAttempts, publishAssessment, type AttemptSummary, type QuestionType } from "../../services/assessmentService";
import { errorMessage } from "../../services/errors";
import { listLearners } from "../../services/instructorService";

const FIELD = "mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-base text-slate-950 focus-visible:outline-2 focus-visible:outline-blue-700";

// A SUBMITTED score covers only the auto-graded questions. Offline practice records never carry an official score.
const attemptSummary = (item: AttemptSummary, maxPoints: number): string => {
  if (item.offlineSync) return "Offline practice, not graded · no official score";
  if (item.status === "IN_PROGRESS") return "In progress · not submitted yet";
  if (item.status === "SUBMITTED") return `Waiting for essay grading · partial score ${item.score ?? 0} / ${maxPoints} (essays not graded)`;
  return `Graded · score ${item.score ?? 0} / ${maxPoints}`;
};

const AssessmentEditor = () => {
  const { assessmentId = "" } = useParams();
  const assessment = useAsync((signal) => getAuthoring(assessmentId, signal), [assessmentId]);
  const [page, setPage] = useState(0);
  const attempts = useAsync((signal) => listAttempts(assessmentId, page, signal), [assessmentId, page]);
  const courseId = assessment.data?.courseId;
  // Attempts carry only account ids; names come from the course's learner list (first 50 learners).
  const learners = useAsync((signal) => (courseId ? listLearners(courseId, { page: 0, size: 50 }, signal) : Promise.resolve(undefined)), [courseId]);
  const learnerName = (studentId: string) => learners.data?.content.find((learner) => learner.userId === studentId)?.learnerName ?? "Learner (name not available)";
  const [type, setType] = useState<QuestionType>("MULTIPLE_CHOICE");
  const [prompt, setPrompt] = useState("");
  const [options, setOptions] = useState(["", "", ""]);
  const [correct, setCorrect] = useState("");
  const [points, setPoints] = useState("1");
  const [explanation, setExplanation] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const run = async (action: () => Promise<unknown>, success: string): Promise<boolean> => {
    setBusy(true); setError(null); setNotice(null);
    try { await action(); setNotice(success); assessment.reload(); attempts.reload(); return true; }
    catch (err) { setError(errorMessage(err)); return false; }
    finally { setBusy(false); }
  };

  const add = (event: FormEvent) => {
    event.preventDefault();
    const choices = options.map((x) => x.trim()).filter(Boolean);
    if (type === "MULTIPLE_CHOICE" && (choices.length < 2 || !choices.includes(correct))) {
      setError("Add at least two choices and select the correct answer."); return;
    }
    void run(() => addQuestion(assessmentId, {
      questionOrder: Math.max(0, ...(assessment.data?.questions.map((q) => q.questionOrder) ?? [])) + 1,
      questionType: type, content: prompt.trim(),
      optionsJson: type === "MULTIPLE_CHOICE" ? JSON.stringify(choices) : null,
      correctAnswer: type === "MULTIPLE_CHOICE" ? correct : null,
      explanation: explanation.trim() || null,
      points: Number(points),
    }), "Question added.").then((saved) => { if (saved) { setPrompt(""); setOptions(["", "", ""]); setCorrect(""); setExplanation(""); } });
  };

  if (assessment.loading) return <div className="page-shell"><Spinner label="Loading assessment" /></div>;
  if (assessment.error || !assessment.data) return <div className="page-shell"><ErrorMessage error={assessment.error} onRetry={assessment.reload} /></div>;
  const data = assessment.data;
  return (
    <div className="page-shell space-y-7">
      <header>
        <Link to={`/instructor/courses/${data.courseId}/assessments`} className="text-sm font-medium text-blue-800 hover:underline">← All assessments</Link>
        <div className="mt-4 flex flex-wrap items-center gap-3"><h1 className="text-3xl font-bold text-slate-950">{data.title}</h1><span className="rounded-full bg-blue-50 px-3 py-1 text-xs font-bold text-blue-800">{data.status === "DRAFT" ? "Draft" : "Published"}</span></div>
        <p className="mt-2 text-slate-600">{data.mode === "PRACTICE" ? "Practice" : "Graded"} · {data.questions.length} questions · {data.totalPoints} points</p>
      </header>
      {error && <div role="alert" className="rounded-xl bg-red-50 p-4 text-red-800">{error}</div>}
      {notice && <div role="status" className="rounded-xl bg-teal-50 p-4 text-teal-900">{notice}</div>}
      <div className="grid gap-8 lg:grid-cols-[minmax(0,1fr)_minmax(20rem,0.9fr)]">
        <section aria-labelledby="questions-title" className="space-y-4">
          <h2 id="questions-title" className="text-xl font-bold">Questions</h2>
          {data.questions.length === 0 && <p className="rounded-xl bg-amber-50 p-4 text-amber-900">Add at least one question to publish.</p>}
          {data.questions.map((q) => <article key={q.id} className="surface-card p-5"><h3 className="font-bold">{q.questionOrder}. {q.content}</h3><p className="mt-2 text-sm text-slate-600">{q.questionType === "ESSAY" ? "Essay" : "Multiple choice"} · {q.points} points</p>{q.correctAnswer && <p className="mt-1 text-sm text-teal-800">Answer: {q.correctAnswer}</p>}</article>)}
          {data.status === "DRAFT" && <Button loading={busy} disabled={data.questions.length === 0} onClick={() => void run(() => publishAssessment(data.id), "Assessment published. Students can now start it.")}>Publish assessment</Button>}
        </section>
        {data.status === "DRAFT" && <section aria-labelledby="add-question" className="surface-card h-fit p-6">
          <h2 id="add-question" className="text-xl font-bold">Add a question</h2>
          <form className="mt-4 space-y-4" onSubmit={add}>
            <label className="block text-sm font-medium">Question<textarea className={FIELD} required rows={3} value={prompt} onChange={(e) => setPrompt(e.target.value)} /></label>
            <label className="block text-sm font-medium">Type<select className={FIELD} value={type} onChange={(e) => setType(e.target.value as QuestionType)}><option value="MULTIPLE_CHOICE">Multiple choice</option><option value="ESSAY">Essay (manual grading)</option></select></label>
            {type === "MULTIPLE_CHOICE" && <div className="space-y-3"><p className="text-sm font-medium">Choices</p>{options.map((option, index) => <label key={index} className="block text-sm">Choice {index + 1}<input className={FIELD} value={option} onChange={(e) => setOptions((old) => old.map((x, i) => i === index ? e.target.value : x))} /></label>)}<Button variant="ghost" size="sm" onClick={() => setOptions((old) => [...old, ""])}>Add choice</Button><label className="block text-sm font-medium">Correct answer<select className={FIELD} value={correct} onChange={(e) => setCorrect(e.target.value)}><option value="">Select a choice</option>{options.map((option, index) => option.trim() && <option key={index} value={option.trim()}>{option.trim()}</option>)}</select></label></div>}
            <label className="block text-sm font-medium">Points<input type="number" min="0.01" step="0.01" className={FIELD} required value={points} onChange={(e) => setPoints(e.target.value)} /></label>
            {type === "MULTIPLE_CHOICE" && <label className="block text-sm font-medium">Explanation (optional)<textarea className={FIELD} rows={2} value={explanation} onChange={(e) => setExplanation(e.target.value)} /></label>}
            <Button type="submit" loading={busy} className="w-full">Save question</Button>
          </form>
        </section>}
      </div>
      {data.status === "PUBLISHED" && <section aria-labelledby="attempts-title" className="space-y-4">
        <h2 id="attempts-title" className="text-xl font-bold">Student attempts</h2>
        {attempts.loading && <Spinner label="Loading attempts" />}
        {attempts.error !== undefined && <ErrorMessage error={attempts.error} onRetry={attempts.reload} />}
        {attempts.data?.content.length === 0 && <p className="text-slate-600">No attempts yet.</p>}
        <ul className="space-y-2">{attempts.data?.content.map((item) => <li key={item.attemptId} className="surface-card flex flex-wrap items-center justify-between gap-3 p-4"><div><p className="font-medium">{learnerName(item.studentId)}</p><p className="text-sm text-slate-500">Started {new Date(item.startedAt).toLocaleString("en-GB")}</p><p className="text-sm text-slate-600">{attemptSummary(item, data.totalPoints)}</p></div>{/* The API refuses to grade offline practice records and attempts that are not submitted. */}
{!item.offlineSync && item.status !== "IN_PROGRESS" && <Link className="font-medium text-blue-800 hover:underline" to={`/instructor/attempts/${item.attemptId}/grade`}>Review attempt →</Link>}</li>)}</ul>
        {attempts.data && <Pagination page={attempts.data.page} onChange={setPage} />}
      </section>}
    </div>
  );
};

export default AssessmentEditor;

import { Link, useParams } from "react-router-dom";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { getResult } from "../../services/assessmentService";

const ResultPage = () => {
  const { attemptId = "" } = useParams();
  const result = useAsync((signal) => getResult(attemptId, signal), [attemptId]);
  if (result.loading) return <div className="page-shell"><Spinner label="Loading result" /></div>;
  if (result.error || !result.data) return <div className="page-shell"><ErrorMessage error={result.error} onRetry={result.reload} /></div>;
  const data = result.data;
  if (data.status === "IN_PROGRESS") return (
    <div className="page-shell max-w-3xl space-y-4">
      <Link to="/learn" className="text-sm font-medium text-blue-800 hover:underline">← My learning</Link>
      <section className="surface-card p-6 sm:p-8">
        <h1 className="text-2xl font-bold text-slate-950">This attempt is not submitted yet</h1>
        <p className="mt-3 text-slate-600">A result appears after the attempt is submitted. If the time limit has just ended, the saved answers are submitted automatically a little later.</p>
        <div className="mt-4 flex flex-wrap items-center gap-4">
          <Link to={`/attempts/${attemptId}`} className="font-semibold text-blue-800 underline">Return to the attempt</Link>
          <button type="button" className="font-semibold text-blue-800 underline" onClick={result.reload}>Check again</button>
        </div>
      </section>
    </div>
  );
  return (
    <div className="page-shell max-w-3xl space-y-6">
      <Link to="/learn" className="text-sm font-medium text-blue-800 hover:underline">← My learning</Link>
      <header className="surface-card p-6 sm:p-8">
        <p className="text-sm font-semibold uppercase tracking-widest text-blue-700">Assessment result</p>
        <h1 className="mt-2 text-3xl font-bold text-slate-950">{data.status === "SUBMITTED" ? "Waiting for your instructor" : "Attempt complete"}</h1>
        {/* The score is shown as soon as the attempt is submitted. SUBMITTED means some essay answers are not graded
            yet, so the number is partial; GRADED means it is final. The status alone tells the two apart. */}
        <p className="mt-3 text-slate-600">{data.totalScore === null
          ? "No score yet."
          : data.status === "SUBMITTED"
            ? `${data.totalScore} / ${data.maxPoints} points so far. Essay questions are still being graded.`
            : `${data.totalScore} / ${data.maxPoints} points`}</p>
      </header>
      <div className="space-y-4">
        {data.details.map((q, index) => (
          <section key={q.questionId} className="surface-card p-5">
            <h2 className="font-bold text-slate-950">{index + 1}. {q.content}</h2>
            <p className="mt-3 text-sm text-slate-700"><strong>Your answer:</strong> {q.studentAnswer || "No answer"}</p>
            {q.earnedPoints !== null && <p className="mt-1 text-sm text-slate-700">Points: {q.earnedPoints} / {q.maxPoints}</p>}
            {q.correctAnswer && <p className="mt-2 text-sm text-teal-900"><strong>Correct answer:</strong> {q.correctAnswer}</p>}
            {q.explanation && <p className="mt-1 text-sm text-slate-600">{q.explanation}</p>}
            {q.instructorFeedback && <p className="mt-2 rounded-xl bg-blue-50 p-3 text-sm text-blue-900"><strong>Instructor feedback:</strong> {q.instructorFeedback}</p>}
          </section>
        ))}
      </div>
    </div>
  );
};

export default ResultPage;

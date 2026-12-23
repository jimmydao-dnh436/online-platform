import { Link, useLocation, useParams } from "react-router-dom";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatDateTime, formatNumber, formatScore } from "../../lib/format";
import { getResult, type QuestionResult } from "../../services/assessmentService";
import { readAttemptState } from "./attemptState";
import AttemptUnavailable from "./AttemptUnavailable";

// Words, not colour alone, say how an answer went.
const outcome = (q: QuestionResult): { label: string; tone: string } | null => {
  if (q.earnedPoints === null) return { label: "Awaiting grading", tone: "bg-amber-50 text-amber-900" };
  if (q.questionType !== "MULTIPLE_CHOICE") return null;
  return q.earnedPoints >= q.maxPoints
    ? { label: "Correct", tone: "bg-green-50 text-green-900" }
    : { label: "Incorrect", tone: "bg-red-50 text-red-800" };
};

const ResultPage = () => {
  const { attemptId = "" } = useParams();
  const state = readAttemptState(useLocation().state);
  const result = useAsync((signal) => getResult(attemptId, signal), [attemptId]);
  if (result.loading) return <div className="page-shell"><Spinner label="Loading result" /></div>;
  if (result.error || !result.data) return <AttemptUnavailable error={result.error} onRetry={result.reload} />;
  const data = result.data;
  const assessmentsPath = `/learn/${data.courseId}/assessments`;
  const back = (
    <p className="flex flex-wrap gap-4 text-sm font-medium">
      <Link to={assessmentsPath} className="text-blue-800 hover:underline">← Back to assessments</Link>
      <Link to="/results" className="text-blue-800 hover:underline">My results</Link>
    </p>
  );
  if (data.status === "IN_PROGRESS") return (
    <div className="page-shell max-w-3xl space-y-4">
      {back}
      <section className="surface-card p-6 sm:p-8">
        <h1 className="text-2xl font-bold text-slate-950">This attempt is not submitted yet</h1>
        <p className="mt-3 text-slate-600">A result appears after the attempt is submitted. If the time limit has just ended, the saved answers are submitted automatically a little later.</p>
        <div className="mt-4 flex flex-wrap items-center gap-4">
          <Link to={`/attempts/${attemptId}`} state={state} className="font-semibold text-blue-800 underline">Return to the attempt</Link>
          <button type="button" className="font-semibold text-blue-800 underline" onClick={result.reload}>Check again</button>
        </div>
      </section>
    </div>
  );
  // The score is shown as soon as the attempt is submitted. SUBMITTED means some essay answers are not graded
  // yet, so the number is partial; GRADED means it is final. The status alone tells the two apart.
  const score = data.totalScore === null
    ? "No score yet."
    : data.status === "SUBMITTED"
      ? `${formatScore(data.totalScore, data.maxPoints)} so far. Essay questions are still being graded.`
      : `${formatScore(data.totalScore, data.maxPoints)}${data.maxPoints > 0 ? ` (${Math.round((data.totalScore / data.maxPoints) * 100)}%)` : ""}`;
  return (
    <div className="page-shell max-w-3xl space-y-6">
      {back}
      <header className="surface-card p-6 sm:p-8">
        <p className="text-sm font-semibold uppercase tracking-widest text-blue-700">Assessment result · {data.assessmentTitle}</p>
        <h1 className="mt-2 text-3xl font-bold text-slate-950">{data.status === "SUBMITTED" ? "Waiting for your instructor" : "Attempt complete"}</h1>
        <p className="mt-3 text-slate-600">{score}</p>
        {data.submittedAt && <p className="mt-1 text-sm text-slate-600">Submitted {formatDateTime(data.submittedAt)}</p>}
      </header>
      <div className="space-y-4">
        {data.details.map((q, index) => {
          const mark = outcome(q);
          return (
            <section key={q.questionId} className="surface-card p-5">
              <h2 className="font-bold text-slate-950 break-words">{index + 1}. {q.content}</h2>
              <p className="mt-3 whitespace-pre-wrap break-words text-sm text-slate-700"><strong>Your answer:</strong> {q.studentAnswer || "No answer"}</p>
              {mark && <p className={`mt-2 inline-block rounded-full px-3 py-1 text-xs font-bold ${mark.tone}`}>{mark.label}</p>}
              {q.earnedPoints !== null && <p className="mt-1 text-sm text-slate-700">Points: {formatNumber(q.earnedPoints)} / {formatNumber(q.maxPoints)}</p>}
              {q.correctAnswer && <p className="mt-2 text-sm text-teal-900"><strong>Correct answer:</strong> {q.correctAnswer}</p>}
              {q.explanation && <p className="mt-1 whitespace-pre-wrap text-sm text-slate-600">{q.explanation}</p>}
              {q.instructorFeedback && <p className="mt-2 whitespace-pre-wrap rounded-xl bg-blue-50 p-3 text-sm text-blue-900"><strong>Instructor feedback:</strong> {q.instructorFeedback}</p>}
            </section>
          );
        })}
      </div>
      {/* The way back is already at the top; only an unlimited assessment adds a retake link here. */}
      {state.maxAttempts === null && <Link to={assessmentsPath} className="inline-block font-semibold text-blue-800 underline">Try again</Link>}
    </div>
  );
};

export default ResultPage;

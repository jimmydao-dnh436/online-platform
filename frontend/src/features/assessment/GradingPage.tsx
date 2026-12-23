import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatNumber, formatPerson, formatScore } from "../../lib/format";
import { getGrading, gradeAttempt, type GradingView, type QuestionResult } from "../../services/assessmentService";
import { errorMessage, isCode } from "../../services/errors";

/** What the grader typed, per question. A field that was not touched stays undefined and shows the saved value. */
interface Draft {
  points?: string;
  feedback?: string;
}

const savedPoints = (q: QuestionResult) => String(q.earnedPoints ?? "");

// Differs from what is saved now: shown after a conflict, so both versions can be compared before saving again.
const differs = (q: QuestionResult, draft: Draft | undefined) =>
  (draft?.points !== undefined && draft.points !== savedPoints(q)) ||
  (draft?.feedback !== undefined && draft.feedback !== (q.instructorFeedback ?? ""));

const Grading = ({ attemptId }: { attemptId: string }) => {
  const result = useAsync((signal) => getGrading(attemptId, signal), [attemptId]);
  // The answer to a save is the newest view until a later load returns a higher version.
  const [saved, setSaved] = useState<GradingView | null>(null);
  const [drafts, setDrafts] = useState<Record<string, Draft>>({});
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState(false);
  const [conflict, setConflict] = useState<"none" | "stale" | "reloaded">("none");

  const data = saved && saved.version >= (result.data?.version ?? 0) ? saved : result.data;

  if (!data) {
    return (
      <div className="page-shell max-w-3xl space-y-4">
        {result.loading ? <Spinner label="Loading attempt" /> : (
          <>
            <Link to="/instructor" className="text-sm font-medium text-blue-800 hover:underline">← My courses</Link>
            <ErrorMessage error={result.error} onRetry={result.reload} />
          </>
        )}
      </div>
    );
  }

  const essays = data.details.filter((q) => q.questionType === "ESSAY");
  const edit = (questionId: string, change: Draft) => {
    setDrafts((old) => ({ ...old, [questionId]: { ...old[questionId], ...change } }));
    setNotice(false);
  };

  const submit = async () => {
    const grades = essays.map((q) => ({
      questionId: q.questionId,
      max: q.maxPoints,
      points: drafts[q.questionId]?.points ?? savedPoints(q),
      instructorFeedback: drafts[q.questionId]?.feedback ?? q.instructorFeedback ?? "",
    }));
    if (grades.some(({ points, max }) => points === "" || !Number.isFinite(Number(points)) || Number(points) < 0 || Number(points) > max)) {
      setError("Enter valid points for every essay question.");
      return;
    }
    setBusy(true); setError(null); setNotice(false);
    try {
      const updated = await gradeAttempt(attemptId, data.version, grades.map(({ questionId, points, instructorFeedback }) => ({ questionId, earnedPoints: Number(points), instructorFeedback })));
      setSaved(updated);
      setDrafts({});
      setConflict("none");
      setNotice(true);
    } catch (err) {
      if (isCode(err, "GRADE_VERSION_CONFLICT")) setConflict("stale");
      else setError(errorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const back = (
    <Link to={`/instructor/courses/${data.courseId}/assessments/${data.assessmentId}/grading`} className="text-sm font-medium text-blue-800 hover:underline">← Submissions</Link>
  );
  if (data.status === "IN_PROGRESS") return (
    <div className="page-shell max-w-3xl space-y-4">
      {back}
      <section className="surface-card p-6"><h1 className="text-2xl font-bold">This attempt is still in progress</h1><p className="mt-2 text-slate-600">It can be graded after the learner submits it or the time limit ends.</p></section>
    </div>
  );

  return (
    <div className="page-shell max-w-3xl space-y-6">
      {back}
      <header>
        <p className="text-sm font-semibold uppercase tracking-widest text-blue-700">Grade attempt</p>
        <h1 className="mt-1 text-3xl font-bold break-words">{data.assessmentTitle}</h1>
        <p className="mt-2 font-medium break-words">{formatPerson(data.studentName, data.studentUsername)}</p>
        <p className="mt-1 text-slate-600">{data.status === "SUBMITTED" ? `Waiting for essay grading · Partial score: ${formatScore(data.totalScore ?? 0, data.maxPoints)} (essays not graded)` : `Graded · Final score: ${formatScore(data.totalScore ?? 0, data.maxPoints)}`}</p>
      </header>
      {data.details.map((q, index) => {
        const draft = drafts[q.questionId];
        return (
          <section key={q.questionId} className="surface-card p-5">
            <h2 className="font-bold break-words">{index + 1}. {q.content}</h2>
            <p className="mt-3 whitespace-pre-wrap break-words rounded-xl bg-slate-50 p-3 text-sm"><strong>Learner’s answer:</strong> {q.studentAnswer || "No answer"}</p>
            {q.questionType === "ESSAY" ? (
              <>
                <div className="mt-4 grid gap-3 sm:grid-cols-[8rem_1fr]">
                  <label className="text-sm font-medium">Points (out of {formatNumber(q.maxPoints)})<input type="number" min="0" max={q.maxPoints} step="0.01" className="mt-1 w-full rounded-xl border border-slate-300 p-2" value={draft?.points ?? savedPoints(q)} onChange={(event) => edit(q.questionId, { points: event.target.value })} /></label>
                  <label className="text-sm font-medium">Feedback<textarea rows={3} maxLength={5000} className="mt-1 w-full rounded-xl border border-slate-300 p-2" value={draft?.feedback ?? q.instructorFeedback ?? ""} onChange={(event) => edit(q.questionId, { feedback: event.target.value })} /></label>
                </div>
                {conflict === "reloaded" && differs(q, draft) && (
                  <p className="mt-3 whitespace-pre-wrap break-words rounded-xl bg-amber-50 p-3 text-sm text-amber-950">
                    <strong>Saved by the other grader:</strong> {q.earnedPoints === null ? "not graded" : formatScore(q.earnedPoints, q.maxPoints)}{q.instructorFeedback ? ` · ${q.instructorFeedback}` : " · no feedback"}
                  </p>
                )}
              </>
            ) : (
              <p className="mt-2 text-sm text-slate-600">Automatically scored: {formatScore(q.earnedPoints ?? 0, q.maxPoints)}</p>
            )}
          </section>
        );
      })}
      {error && <div role="alert" className="rounded-xl bg-red-50 p-4 text-red-800">{error}</div>}
      {conflict === "stale" && (
        <div role="alert" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-amber-950">
          <p className="font-semibold">Someone else graded this attempt while you were working.</p>
          <p className="mt-1 text-sm">Your grades were not saved. What you typed stays here; reload to see theirs before saving again.</p>
          <Button variant="secondary" size="sm" className="mt-3" onClick={() => { setConflict("reloaded"); result.reload(); }}>Reload their grades</Button>
        </div>
      )}
      {conflict === "reloaded" && !result.loading && (
        <div role="status" className="rounded-xl bg-blue-50 p-4 text-sm text-blue-900">
          <p>Their grades are loaded. Saving replaces them with what the form shows.</p>
          <button type="button" className="mt-2 font-semibold underline" onClick={() => { setDrafts({}); setConflict("none"); }}>Discard my changes and keep theirs</button>
        </div>
      )}
      {result.error !== undefined && <ErrorMessage error={result.error} onRetry={result.reload} />}
      {notice && <div role="status" className="rounded-xl bg-teal-50 p-4 text-teal-900">Grades saved.</div>}
      {essays.length > 0 && <Button loading={busy} disabled={conflict === "stale" || result.loading} onClick={() => void submit()}>Save essay grades</Button>}
    </div>
  );
};

const GradingPage = () => {
  const { attemptId = "" } = useParams();
  return <Grading key={attemptId} attemptId={attemptId} />;
};

export default GradingPage;

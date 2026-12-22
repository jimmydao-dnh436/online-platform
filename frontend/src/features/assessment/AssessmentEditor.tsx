import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatDateTime, formatNumber, formatPoints, formatScore, plural } from "../../lib/format";
import { ASSESSMENT_MODE_LABELS, ASSESSMENT_STATUS_LABELS, ATTEMPT_STATUS_LABELS, QUESTION_TYPE_LABELS } from "../../lib/labels";
import { addQuestion, deleteQuestion, getAuthoring, listAttempts, publishAssessment, updateAssessment, updateQuestion, type AttemptSummary, type Question } from "../../services/assessmentService";
import { errorMessage } from "../../services/errors";
import { listLearners } from "../../services/instructorService";
import AssessmentSettingsForm from "./AssessmentSettingsForm";
import QuestionForm, { type QuestionValues } from "./QuestionForm";

// A SUBMITTED score covers only the auto-graded questions. Offline practice records never carry an official score.
const attemptSummary = (item: AttemptSummary, maxPoints: number): string => {
  if (item.offlineSync) return "Offline practice, not graded · no official score";
  if (item.status === "IN_PROGRESS") return `${ATTEMPT_STATUS_LABELS.IN_PROGRESS} · not submitted yet`;
  const score = formatScore(item.score ?? 0, maxPoints);
  return `${ATTEMPT_STATUS_LABELS[item.status]} · ${item.status === "SUBMITTED" ? `partial score ${score} (essays not graded)` : `score ${score}`}`;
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
  const [editing, setEditing] = useState<string | null>(null);
  const [editingSettings, setEditingSettings] = useState(false);
  const [deleting, setDeleting] = useState<{ question: Question; number: number } | null>(null);
  const [publishing, setPublishing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const run = async (action: () => Promise<unknown>, success: string): Promise<boolean> => {
    setBusy(true); setError(null); setNotice(null);
    try { await action(); setNotice(success); assessment.reload(); attempts.reload(); return true; }
    catch (err) { setError(errorMessage(err)); return false; }
    finally { setBusy(false); }
  };

  if (assessment.loading && !assessment.data) return <div className="page-shell"><Spinner label="Loading assessment" /></div>;
  if (assessment.error || !assessment.data) return <div className="page-shell"><ErrorMessage error={assessment.error} onRetry={assessment.reload} /></div>;
  const data = assessment.data;
  const draft = data.status === "DRAFT";
  const edited = data.questions.find((q) => q.id === editing);

  const add = (values: QuestionValues) => run(() => addQuestion(data.id, {
    ...values,
    questionOrder: Math.max(0, ...data.questions.map((q) => q.questionOrder)) + 1,
    optionsJson: values.optionsJson || null,
    correctAnswer: values.correctAnswer || null,
    explanation: values.explanation || null,
  }), "Question added.");

  const saveEdit = async (values: QuestionValues) => {
    const saved = await run(() => updateQuestion(data.id, editing ?? "", values), "Question saved.");
    if (saved) setEditing(null);
    return saved;
  };

  return (
    <div className="page-shell space-y-7">
      <header>
        <Link to={`/instructor/courses/${data.courseId}/assessments`} className="text-sm font-medium text-blue-800 hover:underline">← All assessments</Link>
        <div className="mt-4 flex flex-wrap items-center gap-3"><h1 className="text-3xl font-bold text-slate-950">{data.title}</h1><span className="rounded-full bg-blue-50 px-3 py-1 text-xs font-bold text-blue-800">{ASSESSMENT_STATUS_LABELS[data.status]}</span></div>
        <p className="mt-2 text-slate-600">
          {ASSESSMENT_MODE_LABELS[data.mode]} · {plural(data.questions.length, "question")} · {formatPoints(data.totalPoints)} · {data.timeLimitMinutes ? plural(data.timeLimitMinutes, "minute") : "No time limit"} · {data.maxAttempts ? plural(data.maxAttempts, "attempt") : "Unlimited attempts"}
        </p>
        {data.description && <p className="mt-2 max-w-2xl whitespace-pre-wrap text-slate-600">{data.description}</p>}
        {draft && !editingSettings && <Button variant="secondary" size="sm" className="mt-3" onClick={() => setEditingSettings(true)}>Edit settings</Button>}
      </header>
      {error && <div role="alert" className="rounded-xl bg-red-50 p-4 text-red-800">{error}</div>}
      {notice && <div role="status" className="rounded-xl bg-teal-50 p-4 text-teal-900">{notice}</div>}
      {draft && editingSettings && (
        <AssessmentSettingsForm assessment={data} busy={busy} onCancel={() => setEditingSettings(false)}
          onSubmit={(body) => void run(() => updateAssessment(data.id, body), "Settings saved.").then((saved) => { if (saved) setEditingSettings(false); })} />
      )}
      <div className="grid gap-8 lg:grid-cols-[minmax(0,1fr)_minmax(20rem,0.9fr)]">
        <section aria-labelledby="questions-title" className="space-y-4">
          <h2 id="questions-title" className="text-xl font-bold">Questions</h2>
          {data.questions.length === 0 && <p className="rounded-xl bg-amber-50 p-4 text-amber-900">Add at least one question to publish.</p>}
          {data.questions.map((q, index) => (
            <article key={q.id} className="surface-card p-5">
              <h3 className="font-bold break-words">{index + 1}. {q.content}</h3>
              <p className="mt-2 text-sm text-slate-600">{QUESTION_TYPE_LABELS[q.questionType]} · {formatPoints(q.points)}</p>
              {q.correctAnswer && <p className="mt-1 text-sm text-teal-800">Answer: {q.correctAnswer}</p>}
              {draft && (
                <div className="mt-3 flex flex-wrap gap-2">
                  <Button variant="secondary" size="sm" disabled={busy} aria-label={`Edit question ${formatNumber(index + 1)}`} onClick={() => { setEditing(q.id); setError(null); setNotice(null); }}>Edit</Button>
                  <Button variant="danger" size="sm" disabled={busy} aria-label={`Delete question ${formatNumber(index + 1)}`} onClick={() => setDeleting({ question: q, number: index + 1 })}>Delete</Button>
                </div>
              )}
            </article>
          ))}
          {draft && <Button loading={busy} disabled={data.questions.length === 0} onClick={() => setPublishing(true)}>Publish assessment</Button>}
        </section>
        {draft && <section aria-labelledby="question-form-title" className="surface-card h-fit p-6">
          <h2 id="question-form-title" className="text-xl font-bold">{edited ? `Edit question ${data.questions.indexOf(edited) + 1}` : "Add a question"}</h2>
          {edited
            ? <QuestionForm key={edited.id} question={edited} busy={busy} onSubmit={saveEdit} onCancel={() => setEditing(null)} />
            : <QuestionForm key="new" busy={busy} onSubmit={add} />}
        </section>}
      </div>
      {!draft && <section aria-labelledby="attempts-title" className="space-y-4">
        <h2 id="attempts-title" className="text-xl font-bold">Learner attempts</h2>
        {attempts.loading && <Spinner label="Loading attempts" />}
        {attempts.error !== undefined && <ErrorMessage error={attempts.error} onRetry={attempts.reload} />}
        {attempts.data?.content.length === 0 && <p className="text-slate-600">No attempts yet.</p>}
        <ul className="space-y-2">{attempts.data?.content.map((item) => <li key={item.attemptId} className="surface-card flex flex-wrap items-center justify-between gap-3 p-4"><div><p className="font-medium">{learnerName(item.studentId)}</p><p className="text-sm text-slate-500">Started {formatDateTime(item.startedAt)}</p><p className="text-sm text-slate-600">{attemptSummary(item, data.totalPoints)}</p></div>{/* The API refuses to grade offline practice records and attempts that are not submitted. */}
{!item.offlineSync && item.status !== "IN_PROGRESS" && <Link className="font-medium text-blue-800 hover:underline" to={`/instructor/attempts/${item.attemptId}/grade`}>Review attempt →</Link>}</li>)}</ul>
        {attempts.data && <Pagination page={attempts.data.page} onChange={setPage} />}
      </section>}

      {publishing && (
        <ConfirmDialog open title="Publish this assessment?" confirmLabel="Publish"
          onCancel={() => setPublishing(false)}
          onConfirm={() => { setPublishing(false); setEditing(null); setEditingSettings(false); void run(() => publishAssessment(data.id), "Assessment published. Learners can now start it."); }}>
          Learners will be able to start it. After publishing, its settings and questions can no longer be changed.
        </ConfirmDialog>
      )}
      {deleting && (
        <ConfirmDialog open danger title={`Delete question ${deleting.number}?`} confirmLabel="Delete question"
          onCancel={() => setDeleting(null)}
          onConfirm={async () => {
            await deleteQuestion(data.id, deleting.question.id);
            if (editing === deleting.question.id) setEditing(null);
            setDeleting(null); setError(null); setNotice("Question deleted."); assessment.reload();
          }}>
          &quot;{deleting.question.content}&quot; will be removed from this assessment.
        </ConfirmDialog>
      )}
    </div>
  );
};

export default AssessmentEditor;

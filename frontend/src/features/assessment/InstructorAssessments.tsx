import { useState, type FormEvent } from "react";
import { Link, Navigate, useNavigate, useParams } from "react-router-dom";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatPoints } from "../../lib/format";
import { ASSESSMENT_MODE_LABELS, ASSESSMENT_STATUS_LABELS } from "../../lib/labels";
import { createAssessment, listAssessments, type AssessmentMode } from "../../services/assessmentService";
import { ApiError, errorMessage } from "../../services/errors";
import { getCourse } from "../../services/instructorService";

const FIELD = "mt-1 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 text-base text-slate-950 focus-visible:outline-2 focus-visible:outline-blue-700";

const InstructorAssessments = () => {
  const { courseId = "" } = useParams();
  const navigate = useNavigate();
  const course = useAsync((signal) => getCourse(courseId, signal), [courseId]);
  const [page, setPage] = useState(0);
  const list = useAsync((signal) => listAssessments(courseId, page, signal), [courseId, page]);
  const [title, setTitle] = useState("");
  const [description, setDescription] = useState("");
  const [mode, setMode] = useState<AssessmentMode>("PRACTICE");
  const [timeLimit, setTimeLimit] = useState("");
  const [maxAttempts, setMaxAttempts] = useState("");
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState<string | null>(null);

  const create = async (event: FormEvent) => {
    event.preventDefault();
    if (!title.trim()) return;
    setBusy(true);
    setActionError(null);
    try {
      const assessment = await createAssessment(courseId, {
        title: title.trim(), description: description.trim(), mode,
        timeLimitMinutes: timeLimit ? Number(timeLimit) : null,
        maxAttempts: maxAttempts ? Number(maxAttempts) : null,
      });
      navigate(`/instructor/assessments/${assessment.id}`);
    } catch (error) {
      setActionError(errorMessage(error));
    } finally { setBusy(false); }
  };

  // Authoring is the owner's. The course editor route sends a teaching assistant to the read-only view.
  if (course.error instanceof ApiError && course.error.status === 403) return <Navigate to={`/instructor/courses/${courseId}`} replace />;

  return (
    <div className="page-shell space-y-8">
      <header>
        <Link to={`/instructor/courses/${courseId}`} className="text-sm font-medium text-blue-800 hover:underline">← Course editor</Link>
        <p className="mt-4 text-sm font-semibold uppercase tracking-widest text-blue-700">Course work</p>
        <h1 className="mt-1 text-3xl font-bold text-slate-950">Assessments</h1>
        <p className="mt-2 text-slate-600">{course.data?.title ?? "Create and manage course assessments"}</p>
      </header>
      {course.error !== undefined && <ErrorMessage error={course.error} onRetry={course.reload} />}
      <div className="grid gap-8 lg:grid-cols-[minmax(0,1fr)_minmax(20rem,0.8fr)]">
        <section aria-labelledby="existing-assessments">
          <h2 id="existing-assessments" className="mb-4 text-xl font-bold text-slate-950">Existing assessments</h2>
          {list.loading && <Spinner label="Loading assessments" />}
          {list.error !== undefined && <ErrorMessage error={list.error} onRetry={list.reload} />}
          {list.data?.content.length === 0 && <EmptyState title="No assessments yet" description="Create a short practice assessment to check learning." />}
          <ul className="space-y-3">
            {list.data?.content.map((item) => (
              <li key={item.id} className="surface-card p-5">
                <Link to={`/instructor/assessments/${item.id}`} className="font-bold text-blue-900 hover:underline">{item.title}</Link>
                <p className="mt-1 text-sm text-slate-600">{ASSESSMENT_MODE_LABELS[item.mode]} · {ASSESSMENT_STATUS_LABELS[item.status]} · {formatPoints(item.totalPoints)}</p>
              </li>
            ))}
          </ul>
          {list.data && <div className="mt-5"><Pagination page={list.data.page} onChange={setPage} /></div>}
        </section>
        <section aria-labelledby="new-assessment" className="surface-card h-fit p-6">
          <h2 id="new-assessment" className="text-xl font-bold text-slate-950">Create an assessment</h2>
          <p className="mt-1 text-sm text-slate-600">Add questions before publishing. Learners see only published assessments.</p>
          {actionError && <div role="alert" className="mt-4 rounded-xl bg-red-50 p-3 text-red-800">{actionError}</div>}
          <form onSubmit={(event) => void create(event)} className="mt-5 space-y-4">
            <label className="block text-sm font-medium text-slate-800">Title<input className={FIELD} required maxLength={200} value={title} onChange={(event) => setTitle(event.target.value)} placeholder="Check your understanding" /></label>
            <label className="block text-sm font-medium text-slate-800">Description<textarea className={FIELD} rows={3} value={description} onChange={(event) => setDescription(event.target.value)} placeholder="What will learners practise?" /></label>
            <label className="block text-sm font-medium text-slate-800">Type<select className={FIELD} value={mode} onChange={(event) => setMode(event.target.value as AssessmentMode)}><option value="PRACTICE">Practice</option><option value="GRADED">Graded</option></select></label>
            <p className="text-sm text-slate-600">{mode === "PRACTICE" ? "Score and answer key are shown after submitting." : "Score is shown after submitting; the answer key stays hidden."}</p>
            <div className="grid grid-cols-2 gap-3">
              <label className="block text-sm font-medium text-slate-800">Minutes<input className={FIELD} type="number" min="1" value={timeLimit} onChange={(event) => setTimeLimit(event.target.value)} placeholder="Optional" /></label>
              <label className="block text-sm font-medium text-slate-800">Max attempts<input className={FIELD} type="number" min="1" value={maxAttempts} onChange={(event) => setMaxAttempts(event.target.value)} placeholder={mode === "GRADED" ? "1 by default" : "Unlimited"} /></label>
            </div>
            <Button type="submit" loading={busy} className="w-full">Create assessment</Button>
          </form>
        </section>
      </div>
    </div>
  );
};

export default InstructorAssessments;

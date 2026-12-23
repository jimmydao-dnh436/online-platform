import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatPoints } from "../../lib/format";
import { ASSESSMENT_MODE_LABELS } from "../../lib/labels";
import { listAllAssessments, listAttempts, type AttemptStatus } from "../../services/assessmentService";
import { findAssistedCourse } from "../../services/instructorService";
import AttemptList from "./AttemptList";
import { FIELD } from "./fieldClass";

type Filter = AttemptStatus | "";

// Used by owners and teaching assistants alike, so it calls only what a grader may call: the course's assessment
// list, the attempts of one assessment and the caller's own assistant memberships.
const Queue = ({ courseId, assessmentId }: { courseId: string; assessmentId: string }) => {
  const [filter, setFilter] = useState<Filter>("SUBMITTED");
  const [page, setPage] = useState(0);
  const assisted = useAsync((signal) => findAssistedCourse(courseId, signal), [courseId]);
  const assessments = useAsync((signal) => listAllAssessments(courseId, signal), [courseId]);
  const attempts = useAsync((signal) => listAttempts(assessmentId, page, signal, filter || undefined), [assessmentId, page, filter]);
  const assessment = assessments.data?.find((item) => item.id === assessmentId);
  const back = assisted.data
    ? { to: `/instructor/assisted/${courseId}?tab=assessments`, label: assisted.data.title }
    : { to: `/instructor/assessments/${assessmentId}`, label: "Assessment editor" };

  return (
    <div className="page-shell max-w-3xl space-y-6">
      {!assisted.loading && <Link to={back.to} className="text-sm font-medium text-blue-800 hover:underline">← {back.label}</Link>}
      <header>
        <p className="text-sm font-semibold uppercase tracking-widest text-blue-700">Submissions</p>
        <h1 className="mt-1 text-3xl font-bold break-words">{assessment?.title ?? "Assessment submissions"}</h1>
        {assessment && <p className="mt-2 text-slate-600">{ASSESSMENT_MODE_LABELS[assessment.mode]} · {formatPoints(assessment.totalPoints)}</p>}
      </header>
      {assessments.error !== undefined && <ErrorMessage error={assessments.error} onRetry={assessments.reload} />}
      <label className="block max-w-xs text-sm font-medium">
        Show
        <select className={FIELD} value={filter} onChange={(event) => { setFilter(event.target.value as Filter); setPage(0); }}>
          <option value="SUBMITTED">Waiting for grading</option>
          <option value="GRADED">Graded</option>
          <option value="">All attempts</option>
        </select>
      </label>
      {(attempts.loading || assessments.loading) && <Spinner label="Loading submissions" />}
      {attempts.error !== undefined && <ErrorMessage error={attempts.error} onRetry={attempts.reload} />}
      {attempts.data && attempts.data.content.length === 0 && (
        <EmptyState
          title={filter === "SUBMITTED" ? "Nothing is waiting for grading" : "No attempts yet"}
          description={filter === "SUBMITTED" ? "Submitted attempts with essay answers to grade appear here." : undefined}
        />
      )}
      {attempts.data && assessment && <AttemptList items={attempts.data.content} maxPoints={assessment.totalPoints} />}
      {attempts.data && <Pagination page={attempts.data.page} onChange={setPage} />}
    </div>
  );
};

const GradingQueuePage = () => {
  const { courseId = "", assessmentId = "" } = useParams();
  return <Queue key={assessmentId} courseId={courseId} assessmentId={assessmentId} />;
};

export default GradingQueuePage;

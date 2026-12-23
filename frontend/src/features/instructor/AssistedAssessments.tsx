import { Link } from "react-router-dom";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { formatPoints } from "../../lib/format";
import { ASSESSMENT_MODE_LABELS } from "../../lib/labels";
import { listAllAssessments } from "../../services/assessmentService";

/** Published assessments, for an assistant with grading permission. Drafts have no attempts and belong to the owner. */
const AssistedAssessments = ({ courseId }: { courseId: string }) => {
  const { data, error, loading, reload } = useAsync((signal) => listAllAssessments(courseId, signal), [courseId]);
  if (loading && !data) return <Spinner label="Loading assessments" />;
  if (error !== undefined || !data) return <ErrorMessage error={error} onRetry={reload} />;
  const published = data.filter((item) => item.status === "PUBLISHED");
  if (published.length === 0) return <EmptyState title="Nothing to grade yet" description="The course has no published assessment." />;
  return (
    <ul className="space-y-3">
      {published.map((item) => (
        <li key={item.id} className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-gray-200 bg-white p-4">
          <div className="min-w-0">
            <h2 className="break-words font-semibold">{item.title}</h2>
            <p className="text-sm text-gray-600">{ASSESSMENT_MODE_LABELS[item.mode]} · {formatPoints(item.totalPoints)}</p>
          </div>
          <Link to={`/instructor/courses/${courseId}/assessments/${item.id}/grading`} className="font-semibold text-blue-800 underline" aria-label={`Grade submissions of ${item.title}`}>Grade submissions</Link>
        </li>
      ))}
    </ul>
  );
};

export default AssistedAssessments;

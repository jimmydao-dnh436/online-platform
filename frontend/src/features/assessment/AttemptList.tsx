import { Link } from "react-router-dom";
import { formatDateTime, formatPerson, formatScore } from "../../lib/format";
import { ATTEMPT_STATUS_LABELS } from "../../lib/labels";
import type { AttemptSummary } from "../../services/assessmentService";
import { useAuth } from "../../useAuth";

// A SUBMITTED score covers only the auto-graded questions. Offline practice records never carry an official score.
const attemptSummary = (item: AttemptSummary, maxPoints: number): string => {
  if (item.offlineSync) return "Offline practice, not graded · no official score";
  if (item.status === "IN_PROGRESS") return `${ATTEMPT_STATUS_LABELS.IN_PROGRESS} · not submitted yet`;
  const score = formatScore(item.score ?? 0, maxPoints);
  return `${ATTEMPT_STATUS_LABELS[item.status]} · ${item.status === "SUBMITTED" ? `partial score ${score} (essays not graded)` : `score ${score}`}`;
};

/** Attempts of one assessment as a grader sees them. */
const AttemptList = ({ items, maxPoints }: { items: AttemptSummary[]; maxPoints: number }) => {
  const { user } = useAuth();
  return (
    <ul className="space-y-2">
      {items.map((item) => {
        const name = formatPerson(item.studentName, item.studentUsername);
        // The server refuses to grade offline practice records, open attempts and the grader's own work.
        const gradable = !item.offlineSync && item.status !== "IN_PROGRESS";
        const own = item.studentId === user?.id;
        return (
          <li key={item.attemptId} className="surface-card flex flex-wrap items-center justify-between gap-3 p-4">
            <div className="min-w-0">
              <p className="font-medium break-words">{name}</p>
              <p className="text-sm text-slate-600">{item.submittedAt ? `Submitted ${formatDateTime(item.submittedAt)}` : `Started ${formatDateTime(item.startedAt)}`}</p>
              <p className="text-sm text-slate-600">{attemptSummary(item, maxPoints)}</p>
            </div>
            {gradable && !own && (
              <Link className="font-medium text-blue-800 hover:underline" aria-label={`${item.status === "SUBMITTED" ? "Grade" : "Review"} the attempt of ${name}`} to={`/instructor/attempts/${item.attemptId}/grade`}>
                {item.status === "SUBMITTED" ? "Grade attempt →" : "Review attempt →"}
              </Link>
            )}
            {gradable && own && <p className="text-sm text-slate-600">Your own attempt. Another grader has to grade it.</p>}
          </li>
        );
      })}
    </ul>
  );
};

export default AttemptList;

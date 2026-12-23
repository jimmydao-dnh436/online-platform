import { Link } from "react-router-dom";
import Button from "../../components/ui/Button";
import Spinner from "../../components/ui/Spinner";
import { useAsync } from "../../hooks/useAsync";
import { listMyAttempts } from "../../services/assessmentService";
import { attemptScoreText } from "../assessment/attemptScore";

const SHOWN = 3;
const LINK = "rounded font-semibold text-blue-800 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600";

// Side panel: the newest attempts, so a learner can reopen a result or finish an open attempt from here.
const RecentResults = () => {
  const attempts = useAsync((signal) => listMyAttempts({ page: 0, size: SHOWN }, signal), []);
  const rows = attempts.data?.content ?? [];

  return (
    <section aria-labelledby="recent-results" className="surface-card p-5">
      <h2 id="recent-results" className="text-lg font-bold text-gray-900">Recent results</h2>
      {attempts.loading && !attempts.data && <Spinner label="Loading recent results" />}
      {/* A side panel must not take over the page: a short line and a retry are enough. */}
      {attempts.error !== undefined && (
        <div className="mt-2 space-y-2">
          <p className="text-sm text-gray-700">Results could not be loaded.</p>
          <Button variant="secondary" size="sm" onClick={attempts.reload}>Try again</Button>
        </div>
      )}
      {attempts.data && rows.length === 0 && (
        <p className="mt-2 text-sm text-gray-700">Assessments you take appear here.</p>
      )}
      {rows.length > 0 && (
        <ul className="mt-3 divide-y divide-gray-200">
          {rows.map((item) => {
            const open = item.status === "IN_PROGRESS";
            // An offline practice record has no result page of its own.
            const target = open ? `/attempts/${item.attemptId}` : item.offlineSync ? null : `/attempts/${item.attemptId}/result`;
            return (
              <li key={item.attemptId} className="py-2.5 text-sm">
                {target ? (
                  <Link to={target} state={{ maxAttempts: item.maxAttempts }} className={`${LINK} break-words`}>
                    {item.assessmentTitle}
                  </Link>
                ) : (
                  <span className="font-semibold text-gray-900 break-words">{item.assessmentTitle}</span>
                )}
                <p className="text-gray-700 break-words">{item.courseTitle ?? "Course no longer available"}</p>
                <p className="text-gray-900">{open ? "In progress" : attemptScoreText(item)}</p>
              </li>
            );
          })}
        </ul>
      )}
      <Link to="/results" className={`${LINK} mt-3 inline-block text-sm`}>My results</Link>
    </section>
  );
};

export default RecentResults;

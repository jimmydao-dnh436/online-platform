import { Link } from "react-router-dom";
import ErrorMessage from "../../components/ui/ErrorMessage";
import { isCode } from "../../services/errors";

/** Shown when an attempt cannot be opened. The server refuses a learner who has left the course. */
const AttemptUnavailable = ({ error, onRetry }: { error: unknown; onRetry: () => void }) => (
  <div className="page-shell max-w-3xl space-y-4">
    <Link to="/results" className="text-sm font-medium text-blue-800 hover:underline">← My results</Link>
    <ErrorMessage
      error={error}
      onRetry={onRetry}
      message={isCode(error, "ASSESSMENT_FORBIDDEN") ? "You can no longer open this attempt. This happens when you have left its course." : undefined}
    />
  </div>
);

export default AttemptUnavailable;

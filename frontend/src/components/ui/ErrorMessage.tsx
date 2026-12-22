import { ApiError, errorMessage } from "../../services/errors";
import Button from "./Button";

interface ErrorMessageProps {
  /** Usually an ApiError; any value is accepted so catch blocks can pass `err` directly. */
  error: unknown;
  /** When given, a Retry button is shown, unless trying again cannot help (no permission, not found). */
  onRetry?: () => void;
  /** Feature-specific wording that replaces the shared sentence. */
  message?: string;
}

const ErrorMessage = ({ error, onRetry, message }: ErrorMessageProps) => {
  const status = error instanceof ApiError ? error.status : undefined;
  // A reference only helps support with a server fault.
  const correlationId = error instanceof ApiError && error.status >= 500 ? error.correlationId : undefined;
  const canRetry = onRetry && status !== 403 && status !== 404;

  return (
    <div role="alert" className="rounded-lg border border-red-300 bg-red-50 p-4 text-red-800">
      <p>{message ?? errorMessage(error)}</p>
      {/* The reference lets support find the request in server logs. */}
      {correlationId && <p className="mt-1 text-xs">Reference: {correlationId}</p>}
      {canRetry && (
        <Button variant="secondary" size="sm" className="mt-3" onClick={onRetry}>
          Try again
        </Button>
      )}
    </div>
  );
};

export default ErrorMessage;

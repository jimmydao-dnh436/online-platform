import { errorMessage } from "../../services/errors";
import Button from "./Button";

interface ErrorMessageProps {
  /** Usually an ApiError; any value is accepted so catch blocks can pass `err` directly. */
  error: unknown;
  /** When given, a Retry button is shown. */
  onRetry?: () => void;
}

const ErrorMessage = ({ error, onRetry }: ErrorMessageProps) => {
  const correlationId =
    typeof error === "object" && error !== null && "correlationId" in error
      ? (error as { correlationId?: string }).correlationId
      : undefined;

  return (
    <div role="alert" className="rounded-lg border border-red-300 bg-red-50 p-4 text-red-800">
      <p>{errorMessage(error)}</p>
      {/* The id lets support find the request in server logs; shown only when the server sent one. */}
      {correlationId && <p className="mt-1 text-xs">Reference: {correlationId}</p>}
      {onRetry && (
        <Button variant="secondary" size="sm" className="mt-3" onClick={onRetry}>
          Try again
        </Button>
      )}
    </div>
  );
};

export default ErrorMessage;

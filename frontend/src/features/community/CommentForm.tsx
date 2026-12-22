import { useId, useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import { useDraft } from "../../hooks/useDraft";
import { errorMessage } from "../../services/errors";
import { COMMENT_MAX_LENGTH } from "../../services/communityService";

interface CommentFormProps {
  userId: string;
  /** Identifies the draft: a new comment, a reply or an edit each keep their own text. */
  draftName: string;
  label: string;
  submitLabel: string;
  initial?: string;
  autoFocus?: boolean;
  /** Rejects when the server refuses; the typed text is then kept. */
  onSubmit: (content: string) => Promise<void>;
  onCancel?: () => void;
}

const CommentForm = ({ userId, draftName, label, submitLabel, initial = "", autoFocus, onSubmit, onCancel }: CommentFormProps) => {
  const id = useId();
  const [value, setValue, clear] = useDraft(userId, draftName, initial);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(undefined);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const content = value.trim();
    if (!content || busy) return;
    setBusy(true);
    setError(undefined);
    try {
      await onSubmit(content);
      clear();
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={(event) => void submit(event)} className="space-y-2">
      <label htmlFor={id} className="block text-sm font-medium text-gray-800">{label}</label>
      <textarea
        id={id}
        value={value}
        rows={3}
        maxLength={COMMENT_MAX_LENGTH}
        autoFocus={autoFocus}
        disabled={busy}
        onChange={(event) => setValue(event.target.value)}
        className="w-full rounded-lg border border-gray-300 bg-white p-3 text-sm text-gray-900 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600 disabled:bg-gray-100"
      />
      {error !== undefined && (
        <p role="alert" className="rounded-lg border border-red-300 bg-red-50 p-3 text-sm text-red-800">
          {errorMessage(error)} Your text is still here.
        </p>
      )}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" size="sm" loading={busy} disabled={!value.trim()}>{submitLabel}</Button>
        {onCancel && (
          <Button size="sm" variant="secondary" disabled={busy} onClick={() => { clear(); onCancel(); }}>
            Cancel
          </Button>
        )}
      </div>
    </form>
  );
};

export default CommentForm;

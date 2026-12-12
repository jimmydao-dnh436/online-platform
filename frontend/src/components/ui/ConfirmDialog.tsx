import { useEffect, useId, useRef, useState, type ReactNode } from "react";
import { errorMessage as sharedErrorMessage } from "../../services/errors";
import Button from "./Button";

interface ConfirmDialogProps {
  /** Whether the dialog is shown. It may stay mounted and be opened again any number of times. */
  open: boolean;
  title: string;
  /** What will happen, in plain words. */
  children: ReactNode;
  confirmLabel: string;
  /** Red confirm button for destructive actions. */
  danger?: boolean;
  /** When set, shows an optional note box (max 500 chars, the backend limit) and passes its text on. */
  noteLabel?: string;
  /** For a parent that runs the action itself and tracks its progress: blocks Cancel, Esc and a second confirm. */
  busy?: boolean;
  /**
   * Runs the action. A returned promise is tracked: while it runs the dialog is busy, and if it
   * rejects the dialog stays open and shows the error. A plain (void) return leaves all of that to
   * the parent, which closes the dialog by setting `open` to false.
   */
  onConfirm: (note: string) => void | Promise<void>;
  onCancel: () => void;
  /** Words an error from `onConfirm`; features with special cases (admin 403) pass their own. */
  errorMessage?: (err: unknown) => string;
}

const NOTE_MAX_LENGTH = 500;

/**
 * Modal confirmation built on the native <dialog>. showModal() gives what a hand-made modal needs:
 * focus moves inside and cannot leave (focus trap), the page behind becomes inert, and Esc fires
 * the `cancel` event. Focus starts on Cancel so a stray Enter never confirms a destructive action,
 * and returns to the element that opened the dialog when it closes.
 */
const ConfirmDialog = ({
  open,
  title,
  children,
  confirmLabel,
  danger = false,
  noteLabel,
  busy: parentBusy = false,
  onConfirm,
  onCancel,
  errorMessage = sharedErrorMessage,
}: ConfirmDialogProps) => {
  const dialogRef = useRef<HTMLDialogElement>(null);
  const [note, setNote] = useState("");
  const [ownBusy, setOwnBusy] = useState(false);
  const [error, setError] = useState<unknown>(undefined);
  const [wasOpen, setWasOpen] = useState(open);
  const titleId = useId();
  const noteId = useId();
  const busy = parentBusy || ownBusy;

  // Every opening starts clean. Resetting while rendering is React's supported way to derive state
  // from a prop change (an effect would first paint the stale note and error).
  if (open !== wasOpen) {
    setWasOpen(open);
    if (open) {
      setNote("");
      setError(undefined);
      setOwnBusy(false);
    }
  }

  // Sync the native dialog with `open`. The cleanup runs when `open` flips or on unmount.
  useEffect(() => {
    const dialog = dialogRef.current;
    if (!open || !dialog) return;
    // Remember the trigger so keyboard users land back on it when the dialog closes.
    const opener = document.activeElement as HTMLElement | null;
    if (!dialog.open) dialog.showModal();
    // Button forwards its props, so the Cancel button is found by its data attribute.
    dialog.querySelector<HTMLButtonElement>("[data-cancel]")?.focus();
    return () => {
      if (dialog.open) dialog.close();
      if (opener && document.contains(opener)) opener.focus();
    };
  }, [open]);

  const confirm = async () => {
    setOwnBusy(true);
    setError(undefined);
    try {
      await onConfirm(note);
      // On success the parent closes the dialog; the next opening resets this state.
    } catch (err) {
      setError(err);
    } finally {
      setOwnBusy(false);
    }
  };

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby={titleId}
      // Esc: never let the browser close the dialog itself; the parent owns the open state. While a
      // request is running Esc is ignored so the result cannot be lost.
      onCancel={(event) => {
        event.preventDefault();
        if (!busy) onCancel();
      }}
      // Browsers only honour preventDefault() on `cancel` once per user activation, so a second Esc
      // can still close the dialog natively. Reopen it if that happens while busy.
      onClose={(event) => {
        if (open && busy && !event.currentTarget.open) event.currentTarget.showModal();
      }}
      className="m-auto w-[min(32rem,calc(100vw-2rem))] rounded-xl border border-gray-200 bg-white p-0 text-gray-900 shadow-xl backdrop:bg-black/50"
    >
      <div className="space-y-4 p-6">
        <h2 id={titleId} className="text-lg font-semibold">
          {title}
        </h2>
        <div className="text-sm text-gray-700">{children}</div>

        {noteLabel && (
          <div>
            <label htmlFor={noteId} className="block text-sm font-medium text-gray-800">
              {noteLabel}
            </label>
            <textarea
              id={noteId}
              value={note}
              maxLength={NOTE_MAX_LENGTH}
              rows={3}
              disabled={busy}
              onChange={(event) => setNote(event.target.value)}
              className="mt-1 w-full rounded-lg border border-gray-300 p-2 text-sm focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600"
            />
            <p className="mt-1 text-xs text-gray-600">
              {note.length}/{NOTE_MAX_LENGTH}
            </p>
          </div>
        )}

        {error !== undefined && (
          <p role="alert" className="rounded-lg border border-red-300 bg-red-50 p-3 text-sm text-red-800">
            {errorMessage(error)}
          </p>
        )}

        <div className="flex flex-wrap justify-end gap-3">
          <Button variant="secondary" disabled={busy} onClick={onCancel} data-cancel>
            Cancel
          </Button>
          <Button variant={danger ? "danger" : "primary"} loading={busy} onClick={() => void confirm()}>
            {confirmLabel}
          </Button>
        </div>
      </div>
    </dialog>
  );
};

export default ConfirmDialog;

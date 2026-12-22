import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Pagination from "../../components/ui/Pagination";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import { useDraft } from "../../hooks/useDraft";
import { useOnline } from "../../hooks/useOnline";
import { formatDateTime } from "../../lib/format";
import {
  createReminder,
  deleteReminder,
  listReminders,
  REMINDER_TITLE_MAX_LENGTH,
  updateReminder,
  type DeadlineReminder,
} from "../../services/communityService";
import { useAuth } from "../../useAuth";
import NeedsConnection from "./NeedsConnection";
import { reminderErrorMessage, toLocalInput } from "./reminderForm";

const INPUT = "mt-1 block w-full rounded-lg border border-gray-300 bg-white px-3 py-2 text-base text-gray-900 focus:outline-none focus-visible:ring-2 focus-visible:ring-blue-600";

interface FormProps {
  userId: string;
  draftName: string;
  initialTitle?: string;
  initialDue?: string;
  submitLabel: string;
  onSubmit: (title: string, dueAt: string) => Promise<void>;
  onCancel?: () => void;
}

/** `dueAt` is typed in the viewer's time zone and sent as an instant. */
const ReminderForm = ({ userId, draftName, initialTitle = "", initialDue = "", submitLabel, onSubmit, onCancel }: FormProps) => {
  const [title, setTitle, clearTitle] = useDraft(userId, `${draftName}:title`, initialTitle);
  const [due, setDue, clearDue] = useDraft(userId, `${draftName}:due`, initialDue);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<unknown>(undefined);
  const clear = () => {
    clearTitle();
    clearDue();
  };

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const date = new Date(due);
    if (!title.trim() || Number.isNaN(date.getTime()) || busy) return;
    setBusy(true);
    setError(undefined);
    try {
      await onSubmit(title.trim(), date.toISOString());
      clear();
    } catch (err) {
      setError(err);
    } finally {
      setBusy(false);
    }
  };

  return (
    <form onSubmit={(event) => void submit(event)} className="space-y-3">
      <label className="block text-sm font-medium text-gray-800">
        What is due
        <input className={INPUT} value={title} maxLength={REMINDER_TITLE_MAX_LENGTH} disabled={busy} onChange={(event) => setTitle(event.target.value)} />
      </label>
      <label className="block text-sm font-medium text-gray-800">
        Due date and time
        <input type="datetime-local" className={INPUT} value={due} min={toLocalInput(new Date())} disabled={busy} onChange={(event) => setDue(event.target.value)} />
      </label>
      {error !== undefined && (
        <p role="alert" className="rounded-lg border border-red-300 bg-red-50 p-3 text-sm text-red-800">{reminderErrorMessage(error)}</p>
      )}
      <div className="flex flex-wrap gap-2">
        <Button type="submit" size="sm" loading={busy} disabled={!title.trim() || !due}>{submitLabel}</Button>
        {onCancel && <Button size="sm" variant="secondary" disabled={busy} onClick={() => { clear(); onCancel(); }}>Cancel</Button>}
      </div>
    </form>
  );
};

const Reminders = ({ courseId, userId, hidden }: { courseId: string; userId: string; hidden: boolean }) => {
  const toast = useToast();
  const [page, setPage] = useState(0);
  const [editing, setEditing] = useState<string | null>(null);
  const [removing, setRemoving] = useState<DeadlineReminder | null>(null);
  const { data, error, loading, reload } = useAsync((signal) => listReminders(courseId, { page, size: 10 }, signal), [courseId, page], { keepPreviousData: true });

  // Removing the last row of a later page leaves it empty: go back one.
  if (!loading && data && data.content.length === 0 && page > 0) setPage(page - 1);

  // The reminder may have been sent since the list was read; show the fresh state after a refusal.
  const reloadOnRefusal = async (action: Promise<unknown>) => {
    try {
      await action;
    } catch (err) {
      reload();
      throw err;
    }
  };

  return (
    <div className="space-y-8">
      {/* The server still accepts changes on a hidden course; it only holds the reminders back. */}
      {hidden && (
        <p role="status" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950">
          This course is hidden, so no reminders are sent until it is visible again.
        </p>
      )}
      <div className="space-y-3 rounded-xl border border-gray-200 bg-white p-5">
        <h2 className="text-lg font-semibold">New deadline reminder</h2>
        <p className="text-sm text-gray-600">
          Enrolled learners are reminded once, during the 24 hours before the due time. Choose a time more than an hour from now.
        </p>
        <ReminderForm
          userId={userId}
          draftName={`reminder:${courseId}`}
          submitLabel="Add reminder"
          onSubmit={async (title, dueAt) => {
            await createReminder(courseId, { title, dueAt });
            toast.show("Reminder added.", "success");
            setPage(0);
            reload();
          }}
        />
      </div>

      <section aria-labelledby="reminder-list" className="space-y-3" aria-live="polite">
        <h2 id="reminder-list" className="text-lg font-semibold">Reminders</h2>
        {loading && !data && <Spinner label="Loading reminders" />}
        {error !== undefined && <ErrorMessage error={error} onRetry={reload} />}
        {data && data.content.length === 0 && error === undefined && <EmptyState title="No reminders yet" />}
        {data && data.content.length > 0 && (
          <>
            <ul className="space-y-3">
              {data.content.map((item) => (
                <li key={item.id} className="rounded-xl border border-gray-200 bg-white p-4">
                  <h3 className="break-words font-semibold text-gray-900">{item.title}</h3>
                  <p className="text-sm text-gray-700">Due {formatDateTime(item.dueAt)}</p>
                  <p className="text-sm text-gray-600">
                    {item.remindedAt ? `Learners reminded ${formatDateTime(item.remindedAt)}` : "Not sent yet"}
                  </p>
                  {editing === item.id ? (
                    <div className="mt-3">
                      <ReminderForm
                        userId={userId}
                        draftName={`reminder-edit:${item.id}`}
                        initialTitle={item.title}
                        initialDue={toLocalInput(new Date(item.dueAt))}
                        submitLabel="Save reminder"
                        onCancel={() => setEditing(null)}
                        onSubmit={async (title, dueAt) => {
                          // An untouched time is left out: the stored one must not be rounded to the minute.
                          const moved = toLocalInput(new Date(dueAt)) !== toLocalInput(new Date(item.dueAt));
                          await reloadOnRefusal(updateReminder(courseId, item.id, { title, dueAt: moved ? dueAt : undefined }));
                          setEditing(null);
                          toast.show("Reminder saved.", "success");
                          reload();
                        }}
                      />
                    </div>
                  ) : (
                    !item.remindedAt && (
                      <div className="mt-2 flex gap-2">
                        <Button size="sm" variant="secondary" onClick={() => setEditing(item.id)} aria-label={`Edit reminder ${item.title}`}>Edit</Button>
                        <Button size="sm" variant="danger" onClick={() => setRemoving(item)} aria-label={`Delete reminder ${item.title}`}>Delete</Button>
                      </div>
                    )
                  )}
                </li>
              ))}
            </ul>
            <Pagination page={data.page} onChange={setPage} />
          </>
        )}
      </section>

      <ConfirmDialog
        open={removing !== null}
        danger
        title="Delete this reminder?"
        confirmLabel="Delete reminder"
        onCancel={() => setRemoving(null)}
        onConfirm={async () => {
          if (!removing) return;
          await reloadOnRefusal(deleteReminder(courseId, removing.id));
          setRemoving(null);
          toast.show("Reminder deleted.", "success");
          reload();
        }}
      >
        “{removing?.title}” will be removed and learners will not be reminded.
      </ConfirmDialog>
    </div>
  );
};

/** Owner-only tab of the course editor. */
const CourseRemindersTab = ({ courseId, hidden }: { courseId: string; hidden: boolean }) => {
  const { user, isOfflineSession } = useAuth();
  const online = useOnline();
  if (!user) return null;
  if (!online || isOfflineSession) return <NeedsConnection what="Deadline reminders" />;
  return <Reminders key={`${user.id}:${courseId}`} courseId={courseId} userId={user.id} hidden={hidden} />;
};

export default CourseRemindersTab;

import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import EmptyState from "../../components/ui/EmptyState";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import {
  addTeamMember,
  getTeam,
  removeTeamMember,
  updateTeamMember,
  type TeamMember,
} from "../../services/instructorService";
import { formatPerson } from "../../lib/format";
import ConfirmDialog from "../../components/ui/ConfirmDialog";
import FormField from "./FormField";
import {
  fieldErrorsOf,
  formatDate,
  INPUT_CLASS,
  instructorErrorMessage,
  isForbidden,
} from "./helpers";
import { useGuardedAction } from "./useGuardedAction";

const nameOf = (member: TeamMember) => formatPerson(member.displayName, member.username);

// Owner-only. An assistant is named by email or username.
const TeamTab = ({ courseId }: { courseId: string }) => {
  const toast = useToast();
  const { data, error, loading, reload } = useAsync((signal) => getTeam(courseId, signal), [courseId]);
  const [account, setAccount] = useState("");
  const [canGrade, setCanGrade] = useState(false);
  const [fieldError, setFieldError] = useState<string | undefined>();
  const [removing, setRemoving] = useState<TeamMember | null>(null);
  const action = useGuardedAction();

  // Runs one write, then reloads the list; a failure becomes a toast (never a crash).
  const perform = (work: () => Promise<void>, success: string) =>
    action.run(async () => {
      try {
        await work();
        toast.show(success, "success");
        reload();
      } catch (err) {
        toast.show(instructorErrorMessage(err), "error");
        // The server points at the field that named the account; both mean this one input.
        const fields = fieldErrorsOf(err);
        setFieldError(fields.email || fields.username ? instructorErrorMessage(err) : undefined);
      } finally {
        setRemoving(null);
      }
    });

  const handleAdd = (event: FormEvent) => {
    event.preventDefault();
    const value = account.trim();
    setFieldError(undefined);
    if (!value) {
      setFieldError("Enter the person’s email or username.");
      return;
    }
    void perform(async () => {
      // A leading "@" is how usernames are written on screen; anywhere else it marks an email address.
      await addTeamMember(courseId, value.indexOf("@") > 0 ? { email: value } : { username: value.replace(/^@/, "") }, canGrade);
      setAccount("");
      setCanGrade(false);
    }, "Teaching assistant added.");
  };

  if (isForbidden(error)) {
    return (
      <p role="alert" className="rounded-lg border border-amber-300 bg-amber-50 p-4 text-amber-900">
        Only the course owner can manage the team.
      </p>
    );
  }

  return (
    <div className="space-y-6">
      <form onSubmit={handleAdd} noValidate className="rounded-xl border border-gray-200 bg-white p-5">
        <h2 className="text-lg font-semibold">Add a teaching assistant</h2>
        <div className="mt-3 space-y-3">
          <FormField id="team-account" label="Email or username" required error={fieldError} hint="The person needs an active account and must not be a learner of this course.">
            <input
              id="team-account"
              className={INPUT_CLASS}
              value={account}
              disabled={action.busy}
              autoComplete="off"
              aria-invalid={fieldError ? true : undefined}
              aria-describedby="team-account-msg"
              onChange={(event) => setAccount(event.target.value)}
            />
          </FormField>
          <label className="flex items-center gap-2 text-sm">
            <input
              type="checkbox"
              checked={canGrade}
              disabled={action.busy}
              onChange={(event) => setCanGrade(event.target.checked)}
            />
            Can grade submissions
          </label>
          <Button type="submit" loading={action.busy}>
            Add to team
          </Button>
        </div>
      </form>

      <section aria-labelledby="team-heading" aria-live="polite">
        <h2 id="team-heading" className="text-lg font-semibold">
          Teaching assistants
        </h2>
        {loading && !data && <Spinner />}
        {error !== undefined && <ErrorMessage error={error} onRetry={reload} />}
        {data && data.members.length === 0 && (
          <div className="mt-3">
            <EmptyState title="No teaching assistants yet" />
          </div>
        )}
        {data && data.members.length > 0 && (
          <ul className="mt-3 space-y-3">
            {data.members.map((member) => (
              <li
                key={member.userId}
                className="flex flex-col gap-3 rounded-xl border border-gray-200 bg-white p-4 sm:flex-row sm:items-center sm:justify-between"
              >
                <div className="min-w-0">
                  <p className="break-words font-medium">{nameOf(member)}</p>
                  <p className="text-xs text-gray-600">
                    Added {formatDate(member.addedAt)} · {member.canGrade ? "Can grade" : "Cannot grade"}
                  </p>
                </div>
                <div className="flex flex-wrap gap-2">
                  <Button
                    variant="secondary"
                    size="sm"
                    disabled={action.busy}
                    aria-label={`${member.canGrade ? "Remove grading permission from" : "Allow grading for"} ${nameOf(member)}`}
                    onClick={() =>
                      void perform(
                        () => updateTeamMember(courseId, member.userId, !member.canGrade).then(() => undefined),
                        "Grading permission updated.",
                      )
                    }
                  >
                    {member.canGrade ? "Remove grading permission" : "Allow grading"}
                  </Button>
                  <Button variant="danger" size="sm" disabled={action.busy} aria-label={`Remove ${nameOf(member)} from the team`} onClick={() => setRemoving(member)}>
                    Remove from team
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>

      {removing && (
        <ConfirmDialog open danger
          title={`Remove ${nameOf(removing)}?`}
          confirmLabel="Remove from team"
          busy={action.busy}
          onConfirm={() =>
            void perform(() => removeTeamMember(courseId, removing.userId), "Teaching assistant removed.")
          }
          onCancel={() => setRemoving(null)}
        >
          They will lose access to this course: its content, its learners and grading.
        </ConfirmDialog>
      )}
    </div>
  );
};

export default TeamTab;

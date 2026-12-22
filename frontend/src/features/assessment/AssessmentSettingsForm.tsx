import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import type { Assessment, updateAssessment } from "../../services/assessmentService";
import { FIELD } from "./fieldClass";

interface SettingsFormProps {
  assessment: Assessment;
  busy: boolean;
  onSubmit: (body: Parameters<typeof updateAssessment>[1]) => void;
  onCancel: () => void;
}

/** Title, description and limits of a draft. The type (practice or graded) is fixed at creation. */
const AssessmentSettingsForm = ({ assessment, busy, onSubmit, onCancel }: SettingsFormProps) => {
  const graded = assessment.mode === "GRADED";
  const [title, setTitle] = useState(assessment.title);
  const [description, setDescription] = useState(assessment.description ?? "");
  const [minutes, setMinutes] = useState(String(assessment.timeLimitMinutes ?? ""));
  const [attempts, setAttempts] = useState(String(assessment.maxAttempts ?? ""));

  const submit = (event: FormEvent) => {
    event.preventDefault();
    onSubmit({
      title: title.trim(),
      description: description.trim(),
      ...(minutes ? { timeLimitMinutes: Number(minutes) } : { clearTimeLimitMinutes: true }),
      ...(attempts ? { maxAttempts: Number(attempts) } : { clearMaxAttempts: true }),
    });
  };

  return (
    <form onSubmit={submit} className="surface-card space-y-4 p-6" aria-labelledby="settings-title">
      <h2 id="settings-title" className="text-xl font-bold">Assessment settings</h2>
      <label className="block text-sm font-medium">Title<input className={FIELD} required maxLength={200} autoFocus value={title} onChange={(e) => setTitle(e.target.value)} /></label>
      <label className="block text-sm font-medium">Description<textarea className={FIELD} rows={3} value={description} onChange={(e) => setDescription(e.target.value)} /></label>
      <div className="grid gap-3 sm:grid-cols-2">
        <label className="block text-sm font-medium">Time limit in minutes<input className={FIELD} type="number" min="1" step="1" placeholder="No time limit" value={minutes} onChange={(e) => setMinutes(e.target.value)} /></label>
        <label className="block text-sm font-medium">Attempts allowed<input className={FIELD} type="number" min="1" step="1" required={graded} placeholder="Unlimited" value={attempts} onChange={(e) => setAttempts(e.target.value)} /></label>
      </div>
      <div className="flex flex-wrap gap-3">
        <Button type="submit" loading={busy}>Save settings</Button>
        <Button variant="secondary" disabled={busy} onClick={onCancel}>Cancel</Button>
      </div>
    </form>
  );
};

export default AssessmentSettingsForm;

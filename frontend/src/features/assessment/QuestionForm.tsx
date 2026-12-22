import { useState, type FormEvent } from "react";
import Button from "../../components/ui/Button";
import { QUESTION_TYPE_LABELS } from "../../lib/labels";
import { parseOptions, type Question, type QuestionType } from "../../services/assessmentService";
import { FIELD } from "./fieldClass";

/** The content of one question as typed; an empty string means "none". */
export interface QuestionValues {
  questionType: QuestionType;
  content: string;
  optionsJson: string;
  correctAnswer: string;
  explanation: string;
  points: number;
}

interface QuestionFormProps {
  /** Present when editing. Mount under a `key` so each question starts with its own values. */
  question?: Question;
  busy: boolean;
  /** Resolves to false when saving failed, so what was typed stays. */
  onSubmit: (values: QuestionValues) => Promise<boolean>;
  onCancel?: () => void;
}

const QuestionForm = ({ question, busy, onSubmit, onCancel }: QuestionFormProps) => {
  const [type, setType] = useState<QuestionType>(question?.questionType ?? "MULTIPLE_CHOICE");
  const [prompt, setPrompt] = useState(question?.content ?? "");
  const [options, setOptions] = useState(() => {
    const saved = parseOptions(question?.optionsJson ?? null);
    return saved.length > 0 ? saved : ["", "", ""];
  });
  const [correct, setCorrect] = useState(question?.correctAnswer?.trim() ?? "");
  const [points, setPoints] = useState(String(question?.points ?? 1));
  const [explanation, setExplanation] = useState(question?.explanation ?? "");
  const [problem, setProblem] = useState<string | null>(null);

  const submit = async (event: FormEvent) => {
    event.preventDefault();
    const choices = options.map((x) => x.trim()).filter(Boolean);
    const multiple = type === "MULTIPLE_CHOICE";
    if (multiple && (choices.length < 2 || !choices.includes(correct))) { setProblem("Add at least two choices and select the correct answer."); return; }
    if (multiple && new Set(choices.map((x) => x.toLowerCase())).size !== choices.length) { setProblem("Each choice must be different."); return; }
    setProblem(null);
    const saved = await onSubmit({
      questionType: type,
      content: prompt.trim(),
      optionsJson: multiple ? JSON.stringify(choices) : "",
      correctAnswer: multiple ? correct : "",
      explanation: explanation.trim(),
      points: Number(points),
    });
    if (saved && !question) { setPrompt(""); setOptions(["", "", ""]); setCorrect(""); setExplanation(""); }
  };

  return (
    <form className="mt-4 space-y-4" onSubmit={(event) => void submit(event)}>
      {problem && <p role="alert" className="rounded-xl bg-red-50 p-3 text-sm text-red-800">{problem}</p>}
      <label className="block text-sm font-medium">Question<textarea className={FIELD} required rows={3} autoFocus={question !== undefined} value={prompt} onChange={(e) => setPrompt(e.target.value)} /></label>
      <label className="block text-sm font-medium">Type<select className={FIELD} value={type} onChange={(e) => setType(e.target.value as QuestionType)}><option value="MULTIPLE_CHOICE">{QUESTION_TYPE_LABELS.MULTIPLE_CHOICE}</option><option value="ESSAY">{QUESTION_TYPE_LABELS.ESSAY} (graded by hand)</option></select></label>
      {type === "MULTIPLE_CHOICE" && (
        <div className="space-y-3">
          <p className="text-sm font-medium">Choices</p>
          {options.map((option, index) => <label key={index} className="block text-sm">Choice {index + 1}<input className={FIELD} value={option} onChange={(e) => setOptions((old) => old.map((x, i) => i === index ? e.target.value : x))} /></label>)}
          <Button variant="ghost" size="sm" onClick={() => setOptions((old) => [...old, ""])}>Add choice</Button>
          <label className="block text-sm font-medium">Correct answer<select className={FIELD} value={correct} onChange={(e) => setCorrect(e.target.value)}><option value="">Select a choice</option>{options.map((option, index) => option.trim() && <option key={index} value={option.trim()}>{option.trim()}</option>)}</select></label>
        </div>
      )}
      <label className="block text-sm font-medium">Points<input type="number" min="0.01" step="0.01" className={FIELD} required value={points} onChange={(e) => setPoints(e.target.value)} /></label>
      <label className="block text-sm font-medium">Explanation (optional)<textarea className={FIELD} rows={2} value={explanation} onChange={(e) => setExplanation(e.target.value)} /></label>
      <div className="flex flex-wrap gap-3">
        <Button type="submit" loading={busy} className="flex-1">{question ? "Save changes" : "Save question"}</Button>
        {onCancel && <Button variant="secondary" disabled={busy} onClick={onCancel}>Cancel</Button>}
      </div>
    </form>
  );
};

export default QuestionForm;

import { apiJson } from "./api";
import { toQuery, type Page } from "./pagination";

export type AssessmentMode = "PRACTICE" | "GRADED";
export type AssessmentStatus = "DRAFT" | "PUBLISHED";
export type QuestionType = "MULTIPLE_CHOICE" | "ESSAY";
export type AttemptStatus = "IN_PROGRESS" | "SUBMITTED" | "GRADED";

export interface AssessmentSummary {
  id: string;
  courseId: string;
  lessonId: string | null;
  title: string;
  description: string | null;
  mode: AssessmentMode;
  status: AssessmentStatus;
  timeLimitMinutes: number | null;
  maxAttempts: number | null;
  totalPoints: number;
  createdAt: string;
}

export interface Question {
  id: string;
  questionOrder: number;
  questionType: QuestionType;
  content: string;
  optionsJson: string | null;
  correctAnswer: string | null;
  explanation: string | null;
  points: number;
}

export interface Assessment extends AssessmentSummary {
  questions: Question[];
}

export interface Attempt {
  attemptId: string;
  assessmentId: string;
  status: AttemptStatus;
  startedAt: string;
  deadlineAt: string | null;
  submittedAt: string | null;
  score: number | null;
  questions: Question[];
}

export interface AttemptDetail {
  attemptId: string;
  assessmentId: string;
  status: AttemptStatus;
  startedAt: string;
  deadlineAt: string | null;
  submittedAt: string | null;
  /** Revision of the server-side draft; every autosave must send the latest one. */
  draftRevision: number;
  questions: Array<Pick<Question, "id" | "questionOrder" | "questionType" | "content" | "optionsJson" | "points"> & { savedAnswer: string | null }>;
}

export interface QuestionResult {
  questionId: string;
  questionOrder: number;
  questionType: QuestionType;
  content: string;
  studentAnswer: string | null;
  correctAnswer: string | null;
  explanation: string | null;
  earnedPoints: number | null;
  maxPoints: number;
  instructorFeedback: string | null;
}

export interface AttemptResult {
  attemptId: string;
  assessmentId: string;
  status: AttemptStatus;
  totalScore: number | null;
  maxPoints: number;
  submittedAt: string | null;
  details: QuestionResult[];
}

export interface AttemptSummary {
  attemptId: string;
  assessmentId: string;
  studentId: string;
  status: AttemptStatus;
  offlineSync: boolean;
  score: number | null;
  startedAt: string;
  deadlineAt: string | null;
  submittedAt: string | null;
}

export const parseOptions = (raw: string | null): string[] => {
  if (!raw) return [];
  try {
    const value: unknown = JSON.parse(raw);
    return Array.isArray(value) ? value.filter((option): option is string => typeof option === "string") : [];
  } catch {
    return [];
  }
};

export const listAssessments = (courseId: string, page = 0, signal?: AbortSignal) =>
  apiJson<Page<AssessmentSummary>>(`/courses/${encodeURIComponent(courseId)}/assessments${toQuery({ page, size: 20 })}`, { signal });

export const createAssessment = (courseId: string, body: { title: string; description: string; mode: AssessmentMode; timeLimitMinutes: number | null; maxAttempts: number | null }) =>
  apiJson<Assessment>(`/courses/${encodeURIComponent(courseId)}/assessments`, { method: "POST", json: body });

export const getAuthoring = (id: string, signal?: AbortSignal) =>
  apiJson<Assessment>(`/assessments/${encodeURIComponent(id)}/authoring`, { signal });

export const addQuestion = (id: string, body: { questionOrder: number; questionType: QuestionType; content: string; optionsJson: string | null; correctAnswer: string | null; explanation: string | null; points: number }) =>
  apiJson<Assessment>(`/assessments/${encodeURIComponent(id)}/questions`, { method: "POST", json: body });

// DRAFT only. A field that is left out keeps its value; "no limit" is asked for with the `clear…` flags.
export const updateAssessment = (id: string, body: { title: string; description: string; timeLimitMinutes?: number; maxAttempts?: number; clearTimeLimitMinutes?: boolean; clearMaxAttempts?: boolean }) =>
  apiJson<Assessment>(`/assessments/${encodeURIComponent(id)}`, { method: "PATCH", json: body });

/** DRAFT only. An empty string clears `optionsJson`, `correctAnswer` or `explanation`. */
export const updateQuestion = (id: string, questionId: string, body: { questionType: QuestionType; content: string; optionsJson: string; correctAnswer: string; explanation: string; points: number }) =>
  apiJson<Assessment>(`/assessments/${encodeURIComponent(id)}/questions/${encodeURIComponent(questionId)}`, { method: "PATCH", json: body });

export const deleteQuestion = (id: string, questionId: string) =>
  apiJson<void>(`/assessments/${encodeURIComponent(id)}/questions/${encodeURIComponent(questionId)}`, { method: "DELETE" });

export const publishAssessment = (id: string) =>
  apiJson<Assessment>(`/assessments/${encodeURIComponent(id)}/publish`, { method: "POST" });

export const startAttempt = (id: string) =>
  apiJson<Attempt>(`/assessments/${encodeURIComponent(id)}/attempts`, { method: "POST" });

export const getAttempt = (id: string, signal?: AbortSignal) =>
  apiJson<AttemptDetail>(`/attempts/${encodeURIComponent(id)}`, { signal });

/**
 * Replaces the server-side draft with `answers`. A stale `revision` is refused with DRAFT_REVISION_CONFLICT.
 * `keepalive` lets the request outlive a closing page; browsers cap such bodies at 64 KiB, so it is skipped above that.
 */
export const saveDraft = (id: string, body: { revision: number; answers: Array<{ questionId: string; answerText: string }> }, keepalive = false) => {
  const payload = JSON.stringify(body);
  return apiJson<{ revision: number; savedAt: string }>(`/attempts/${encodeURIComponent(id)}/answers`, { method: "PUT", body: payload, keepalive: keepalive && new Blob([payload]).size <= 60_000 });
};

export const submitAttempt = (id: string, answers: Array<{ questionId: string; answerText: string }>) =>
  apiJson<AttemptResult>(`/attempts/${encodeURIComponent(id)}/submit`, { method: "POST", json: { answers } });

export const getResult = (id: string, signal?: AbortSignal) =>
  apiJson<AttemptResult>(`/attempts/${encodeURIComponent(id)}/result`, { signal });

export const listAttempts = (id: string, page = 0, signal?: AbortSignal) =>
  apiJson<Page<AttemptSummary>>(`/assessments/${encodeURIComponent(id)}/attempts${toQuery({ page, size: 20 })}`, { signal });

export const getGrading = (id: string, signal?: AbortSignal) =>
  apiJson<AttemptResult>(`/attempts/${encodeURIComponent(id)}/grading`, { signal });

export const gradeAttempt = (id: string, grades: Array<{ questionId: string; earnedPoints: number; instructorFeedback: string }>) =>
  apiJson<AttemptResult>(`/attempts/${encodeURIComponent(id)}/grade`, { method: "PUT", json: { grades } });

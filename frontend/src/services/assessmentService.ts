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
  assessmentTitle: string;
  courseId: string;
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
  assessmentTitle: string;
  courseId: string;
  status: AttemptStatus;
  totalScore: number | null;
  maxPoints: number;
  submittedAt: string | null;
  details: QuestionResult[];
}

/** What a grader sees: the learner, and the version to send back with a grade. The learner's own views omit these. */
export interface GradingView extends AttemptResult {
  studentId: string;
  studentName: string | null;
  studentUsername: string | null;
  version: number;
}

export interface AttemptSummary {
  attemptId: string;
  assessmentId: string;
  studentId: string;
  /** Null, like `studentUsername`, when the account was deleted. */
  studentName: string | null;
  studentUsername: string | null;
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

export const listAssessments = (courseId: string, page = 0, signal?: AbortSignal, size = 20) =>
  apiJson<Page<AssessmentSummary>>(`/courses/${encodeURIComponent(courseId)}/assessments${toQuery({ page, size })}`, { signal });

/** Every assessment of a course the caller may see; a course has few, so all pages are read. */
export const listAllAssessments = async (courseId: string, signal?: AbortSignal): Promise<AssessmentSummary[]> => {
  const all: AssessmentSummary[] = [];
  for (let page = 0; ; page++) {
    const result = await listAssessments(courseId, page, signal, 50);
    all.push(...result.content);
    if (page + 1 >= result.page.totalPages) return all;
  }
};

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

export const listAttempts = (id: string, page = 0, signal?: AbortSignal, status?: AttemptStatus) =>
  apiJson<Page<AttemptSummary>>(`/assessments/${encodeURIComponent(id)}/attempts${toQuery({ page, size: 20, status })}`, { signal });

export const getGrading = (id: string, signal?: AbortSignal) =>
  apiJson<GradingView>(`/attempts/${encodeURIComponent(id)}/grading`, { signal });

/** `expectedVersion` is the version of the view the grader typed against (409 GRADE_VERSION_CONFLICT when stale). */
export const gradeAttempt = (id: string, expectedVersion: number, grades: Array<{ questionId: string; earnedPoints: number; instructorFeedback: string }>) =>
  apiJson<GradingView>(`/attempts/${encodeURIComponent(id)}/grade`, { method: "PUT", json: { expectedVersion, grades } });

/** One row of the learner's own history. `score` is null while in progress and for offline practice records. */
export interface MyAttempt {
  attemptId: string;
  assessmentId: string;
  assessmentTitle: string;
  courseId: string;
  courseTitle: string | null;
  type: AssessmentMode;
  status: AttemptStatus;
  offlineSync: boolean;
  score: number | null;
  maxPoints: number;
  startedAt: string;
  submittedAt: string | null;
  maxAttempts: number | null;
  deadlineAt: string | null;
}

export const listMyAttempts = (params: { courseId?: string; page: number; size: number }, signal?: AbortSignal) =>
  apiJson<Page<MyAttempt>>(`/me/attempts${toQuery({ ...params })}`, { signal });

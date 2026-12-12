import { ApiError } from "./errors";
import { apiJson } from "./api";
import { listAssessments, type AssessmentSummary } from "./assessmentService";
import { getOutline, getResume, openLesson, type CourseOutline, type LessonView, type Resume } from "./learningService";
import type { Page } from "./pagination";

type Pending = { id?: number; operationId: string; userId: string; courseId: string; lessonId: string; kind: "position" | "complete"; position?: { positionSeconds?: number; positionPercent?: number }; recordedAt: string; createdAt: number };
export type PracticePackage = { id: string; courseId: string; title: string; description: string | null; mode: "PRACTICE"; questions: Array<{ id: string; questionOrder: number; questionType: "MULTIPLE_CHOICE" | "ESSAY"; content: string; optionsJson: string | null; correctAnswer: string | null; explanation: string | null; points: number }> };
type PracticeAttempt = { id?: number; userId: string; localAttemptId: string; assessmentId: string; score: number | null; startedAt: string; completedAt: string };
const DB_NAME = "learn-anywhere-offline-v1";
const isNetwork = (error: unknown) => error instanceof ApiError && error.status === 0;

const db = (): Promise<IDBDatabase> => new Promise((resolve, reject) => {
  const request = indexedDB.open(DB_NAME, 2);
  request.onupgradeneeded = () => {
    const database = request.result;
    if (!database.objectStoreNames.contains("content")) database.createObjectStore("content");
    if (!database.objectStoreNames.contains("pending")) database.createObjectStore("pending", { keyPath: "id", autoIncrement: true });
    if (!database.objectStoreNames.contains("practicePending")) database.createObjectStore("practicePending", { keyPath: "id", autoIncrement: true });
  };
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error);
});

const transaction = async <T>(store: "content" | "pending" | "practicePending", mode: IDBTransactionMode, action: (object: IDBObjectStore) => IDBRequest<T>): Promise<T> => {
  const database = await db();
  try {
    return await new Promise<T>((resolve, reject) => {
      const tx = database.transaction(store, mode);
      const request = action(tx.objectStore(store));
      let result: T;
      request.onsuccess = () => { result = request.result; };
      request.onerror = () => reject(request.error);
      tx.oncomplete = () => resolve(result);
      tx.onerror = () => reject(tx.error);
    });
  } finally { database.close(); }
};

const key = (userId: string, kind: string, courseId: string, lessonId = "") => `${userId}:${kind}:${courseId}:${lessonId}`;
const put = (value: unknown, id: string) => transaction("content", "readwrite", (store) => store.put(value, id));
const get = <T>(id: string) => transaction<T | undefined>("content", "readonly", (store) => store.get(id));

export const cachedOutline = async (userId: string, courseId: string, signal?: AbortSignal): Promise<CourseOutline> => {
  try { const value = await getOutline(courseId, signal); await put(value, key(userId, "outline", courseId)); return value; }
  catch (error) { if (!isNetwork(error)) throw error; const value = await get<CourseOutline>(key(userId, "outline", courseId)); if (!value) throw error; return value; }
};

export const cachedResume = async (userId: string, courseId: string, signal?: AbortSignal): Promise<Resume> => {
  try { const value = await getResume(courseId, signal); await put(value, key(userId, "resume", courseId)); return value; }
  catch (error) { if (!isNetwork(error)) throw error; const value = await get<Resume>(key(userId, "resume", courseId)); if (!value) throw error; return value; }
};

export const cachedLesson = async (userId: string, courseId: string, lessonId: string, signal?: AbortSignal): Promise<LessonView> => {
  try { const value = await openLesson(courseId, lessonId, signal); await put(value, key(userId, "lesson", courseId, lessonId)); return value; }
  catch (error) { if (!isNetwork(error)) throw error; const value = await get<LessonView>(key(userId, "lesson", courseId, lessonId)); if (!value) throw error; return value; }
};

export const cachedAssessmentList = async (userId: string, courseId: string, page: number, signal?: AbortSignal): Promise<Page<AssessmentSummary>> => {
  const id = key(userId, "assessments", courseId, String(page));
  try { const value = await listAssessments(courseId, page, signal); await put(value, id); return value; }
  catch (error) { if (!isNetwork(error)) throw error; const value = await get<Page<AssessmentSummary>>(id); if (!value) throw error; return value; }
};

export const cachedPractice = async (userId: string, assessmentId: string, signal?: AbortSignal): Promise<PracticePackage> => {
  const id = key(userId, "practice", assessmentId);
  try { const value = await apiJson<PracticePackage>(`/offline/practice-packages/${encodeURIComponent(assessmentId)}`, { signal }); await put(value, id); return value; }
  catch (error) { if (!isNetwork(error)) throw error; const value = await get<PracticePackage>(id); if (!value) throw error; return value; }
};

export const queuePractice = (attempt: Omit<PracticeAttempt, "id">) => transaction("practicePending", "readwrite", (store) => store.add(attempt));

export const syncPractice = async (userId: string): Promise<number> => {
  const pending = await transaction<PracticeAttempt[]>("practicePending", "readonly", (store) => store.getAll());
  const own = pending.filter((item) => item.userId === userId);
  let synced = 0;
  for (let index = 0; index < own.length; index += 100) {
    const batch = own.slice(index, index + 100);
    try {
      const response = await apiJson<{ results: Array<{ localAttemptId: string; status: "APPLIED" | "DUPLICATE" | "REJECTED" }> }>("/offline/sync", { method: "POST", json: { items: batch.map(({ localAttemptId, assessmentId, score, startedAt, completedAt }) => ({ localAttemptId, assessmentId, score, startedAt, completedAt })) } });
      for (const result of response.results) {
        if (result.status === "REJECTED") continue;
        const id = batch.find((item) => item.localAttemptId === result.localAttemptId)?.id;
        if (id !== undefined) { await transaction("practicePending", "readwrite", (store) => store.delete(id)); synced++; }
      }
    } catch (error) { if (isNetwork(error)) break; }
  }
  return synced;
};

// A learner explicitly downloads one course. Text is self-contained; external media remains online-only.
export const downloadCourse = async (userId: string, courseId: string): Promise<number> => {
  const outline = await cachedOutline(userId, courseId);
  let count = 0;
  for (const chapter of outline.chapters) for (const lesson of chapter.lessons) {
    if (lesson.state === "LOCKED" || lesson.type !== "TEXT") continue;
    await cachedLesson(userId, courseId, lesson.lessonId);
    count++;
  }
  try { await cachedResume(userId, courseId); } catch { /* A course may have no resumable lesson. */ }
  return count;
};

export const queuePosition = (userId: string, courseId: string, lessonId: string, position: Pending["position"]) =>
  transaction("pending", "readwrite", (store) => store.add({ operationId: crypto.randomUUID(), userId, courseId, lessonId, kind: "position", position, recordedAt: new Date().toISOString(), createdAt: Date.now() }));
export const queueCompletion = (userId: string, courseId: string, lessonId: string) =>
  transaction("pending", "readwrite", (store) => store.add({ operationId: crypto.randomUUID(), userId, courseId, lessonId, kind: "complete", recordedAt: new Date().toISOString(), createdAt: Date.now() }));

export const syncOffline = async (userId: string): Promise<number> => {
  const pending = await transaction<Pending[]>("pending", "readonly", (store) => store.getAll());
  let synced = 0;
  const own = pending.filter((entry) => entry.userId === userId).sort((a, b) => a.createdAt - b.createdAt);
  for (let index = 0; index < own.length; index += 100) {
    const batch = own.slice(index, index + 100);
    try {
      const result = await apiJson<{ results: Array<{ operationId: string; status: "APPLIED" | "DUPLICATE" | "IGNORED" | "REJECTED"; code: string | null }> }>("/learning/sync", { method: "POST", json: { operations: batch.map((item) => ({ operationId: item.operationId, type: item.kind === "complete" ? "COMPLETE_LESSON" : "SAVE_POSITION", courseId: item.courseId, lessonId: item.lessonId, positionSeconds: item.position?.positionSeconds ?? null, positionPercent: item.position?.positionPercent ?? null, recordedAt: item.recordedAt })) } });
      for (const response of result.results) {
        if (response.status === "REJECTED") continue;
        const item = batch.find((entry) => entry.operationId === response.operationId);
        const id = item?.id;
        if (id !== undefined) { await transaction("pending", "readwrite", (store) => store.delete(id)); synced++; }
      }
    } catch (error) { if (isNetwork(error)) break; /* Preserve queued writes for a later retry. */ }
  }
  return synced;
};

export const clearOfflineAccount = async (userId: string): Promise<void> => {
  const database = await db();
  try {
    await new Promise<void>((resolve, reject) => {
      const tx = database.transaction(["content", "pending", "practicePending"], "readwrite");
      const contents = tx.objectStore("content");
      const pending = tx.objectStore("pending");
      const practicePending = tx.objectStore("practicePending");
      contents.getAllKeys().onsuccess = (event) => {
        for (const id of (event.target as IDBRequest<IDBValidKey[]>).result) if (String(id).startsWith(`${userId}:`)) contents.delete(id);
      };
      pending.getAll().onsuccess = (event) => {
        for (const item of (event.target as IDBRequest<Pending[]>).result) if (item.userId === userId && item.id) pending.delete(item.id);
      };
      practicePending.getAll().onsuccess = (event) => {
        for (const item of (event.target as IDBRequest<PracticeAttempt[]>).result) if (item.userId === userId && item.id) practicePending.delete(item.id);
      };
      tx.oncomplete = () => resolve();
      tx.onerror = () => reject(tx.error);
    });
  } finally { database.close(); }
};

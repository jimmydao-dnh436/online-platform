import { ApiError } from "./errors";
import { apiJson } from "./api";
import { hasStoredSession, offlineProfile } from "./authService";
import { listAssessments, type AssessmentSummary } from "./assessmentService";
import { getOutline, getResume, openLesson, type CourseOutline, type LessonView, type Resume } from "./learningService";
import type { Page } from "./pagination";

type Pending = { id?: number; operationId: string; userId: string; courseId: string; lessonId: string; kind: "position" | "complete"; position?: { positionSeconds?: number; positionPercent?: number }; recordedAt: string; createdAt: number };
export type PracticePackage = { id: string; courseId: string; title: string; description: string | null; mode: "PRACTICE"; questions: Array<{ id: string; questionOrder: number; questionType: "MULTIPLE_CHOICE" | "ESSAY"; content: string; optionsJson: string | null; correctAnswer: string | null; explanation: string | null; points: number }> };
type PracticeAttempt = { id?: number; userId: string; localAttemptId: string; assessmentId: string; score: number | null; startedAt: string; completedAt: string };
/** Outline with the completions still waiting on this device already applied. */
export type SavedOutline = CourseOutline & { pendingLessonIds?: string[] };
type SyncStatus = "APPLIED" | "DUPLICATE" | "IGNORED" | "REJECTED";
const DB_NAME = "learn-anywhere-offline-v1";

/** The request could not reach the server as this user: no network, or an offline session without tokens. */
export const isUnreachable = (error: unknown): boolean =>
  error instanceof ApiError && (error.status === 0 || (error.status === 401 && !hasStoredSession()));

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

// Network first; the copy saved on this device answers when the server cannot be reached.
const readThrough = async <T>(id: string, load: () => Promise<T>): Promise<T> => {
  try { const value = await load(); await put(value, id); return value; }
  catch (error) {
    if (!isUnreachable(error)) throw error;
    const value = await get<T>(id);
    if (!value) throw error;
    return value;
  }
};

const ownPending = async (userId: string): Promise<Pending[]> =>
  (await transaction<Pending[]>("pending", "readonly", (store) => store.getAll())).filter((item) => item.userId === userId);
const ownPractice = async (userId: string): Promise<PracticeAttempt[]> =>
  (await transaction<PracticeAttempt[]>("practicePending", "readonly", (store) => store.getAll())).filter((item) => item.userId === userId);

const pendingCompletions = async (userId: string, courseId: string): Promise<Set<string>> =>
  new Set((await ownPending(userId)).filter((item) => item.kind === "complete" && item.courseId === courseId).map((item) => item.lessonId));

// Mirrors the server: a completed lesson raises the counts and, with sequential unlock, opens the next one.
const withCompletions = (outline: CourseOutline, lessonIds: Set<string>): SavedOutline => {
  const pendingLessonIds: string[] = [];
  const chapters = outline.chapters.map((chapter) => {
    let added = 0;
    const lessons = chapter.lessons.map((lesson) => {
      if (!lessonIds.has(lesson.lessonId) || lesson.state === "COMPLETED") return lesson;
      pendingLessonIds.push(lesson.lessonId);
      added++;
      return { ...lesson, state: "COMPLETED" as const };
    });
    return { ...chapter, lessons, completedLessons: chapter.completedLessons + added };
  });
  if (pendingLessonIds.length === 0) return outline;
  const next = chapters.flatMap((chapter) => chapter.lessons).find((lesson) => lesson.state !== "COMPLETED");
  if (next?.state === "LOCKED") next.state = "NOT_STARTED";
  const completedLessons = outline.progress.completedLessons + pendingLessonIds.length;
  const percent = Math.min(100, Math.floor((completedLessons * 100) / Math.max(outline.progress.totalLessons, 1)));
  return { ...outline, chapters, progress: { ...outline.progress, completedLessons, percent }, pendingLessonIds };
};

export const cachedOutline = async (userId: string, courseId: string, signal?: AbortSignal): Promise<SavedOutline> => {
  const outline = await readThrough(key(userId, "outline", courseId), () => getOutline(courseId, signal));
  return withCompletions(outline, await pendingCompletions(userId, courseId));
};

export const cachedResume = (userId: string, courseId: string, signal?: AbortSignal): Promise<Resume> =>
  readThrough(key(userId, "resume", courseId), () => getResume(courseId, signal));

export const cachedLesson = async (userId: string, courseId: string, lessonId: string, signal?: AbortSignal): Promise<LessonView> => {
  const lesson = await readThrough(key(userId, "lesson", courseId, lessonId), () => openLesson(courseId, lessonId, signal));
  return (await pendingCompletions(userId, courseId)).has(lessonId) ? { ...lesson, state: "COMPLETED" } : lesson;
};

export const cachedAssessmentList = (userId: string, courseId: string, page: number, signal?: AbortSignal): Promise<Page<AssessmentSummary>> =>
  readThrough(key(userId, "assessments", courseId, String(page)), () => listAssessments(courseId, page, signal));

export const cachedPractice = (userId: string, assessmentId: string, signal?: AbortSignal): Promise<PracticePackage> =>
  readThrough(key(userId, "practice", assessmentId), () => apiJson<PracticePackage>(`/offline/practice-packages/${encodeURIComponent(assessmentId)}`, { signal }));

/** Courses whose outline is on this device, for the offline "My learning" list. */
export const listSavedCourses = async (userId: string): Promise<CourseOutline[]> =>
  transaction<CourseOutline[]>("content", "readonly", (store) => store.getAll(IDBKeyRange.bound(`${userId}:outline:`, `${userId}:outline:\uffff`)));

// ---- Change notification and messages about rejected work ------------------------------------

const listeners = new Set<() => void>();
/** Fires after a sync removed queued items or a message was added or dismissed. */
export const onOfflineChange = (listener: () => void): (() => void) => {
  listeners.add(listener);
  return () => { listeners.delete(listener); };
};
const emitChange = () => listeners.forEach((listener) => listener());

const noticeKey = (userId: string) => `offline-sync-notices:${userId}`;
/** JSON array of plain sentences; a string so React can compare snapshots. */
export const rawSyncNotices = (userId: string | undefined): string =>
  (userId && localStorage.getItem(noticeKey(userId))) || "[]";
const addNotice = (userId: string, message: string) => {
  const notices = JSON.parse(rawSyncNotices(userId)) as string[];
  if (!notices.includes(message)) localStorage.setItem(noticeKey(userId), JSON.stringify([...notices, message]));
};
export const clearSyncNotices = (userId: string) => {
  localStorage.removeItem(noticeKey(userId));
  emitChange();
};

const REJECTION_REASONS: Record<string, string> = {
  LESSON_LOCKED: "the lesson was still locked",
  LESSON_NOT_FOUND: "the lesson is no longer part of the course",
  COURSE_NOT_FOUND: "the course no longer exists",
  NOT_ENROLLED: "you are no longer enrolled in the course",
  STUDY_FORBIDDEN: "you are no longer allowed to study this course",
  COMPLETION_THRESHOLD_NOT_MET: "not enough of the lesson had been watched or read",
  ASSESSMENT_NOT_FOUND: "the practice no longer exists",
  ASSESSMENT_NOT_PUBLISHED: "the practice is no longer published",
  OFFLINE_GRADED_SUBMISSION_FORBIDDEN: "graded assessments cannot be taken offline",
  TIMESTAMP_IN_FUTURE: "the clock on this device was ahead of the server",
  INVALID_TIMESTAMPS: "the recorded times were not valid",
  INVALID_SCORE: "the score no longer matches the practice",
};
const reason = (code: string | null) => (code && REJECTION_REASONS[code]) || "the server did not accept it";
// Rejections the server does not record, so the same item can succeed later (docs/qa/KNOWN_ISSUES.md, KI-FINAL-17).
const RETRY_LATER = new Set(["COURSE_NOT_AVAILABLE", "CONCURRENT_UPDATE"]);

// ---- Queue and sync ---------------------------------------------------------------------------

export const queuePractice = (attempt: Omit<PracticeAttempt, "id">) => transaction("practicePending", "readwrite", (store) => store.add(attempt));
export const queuePosition = (userId: string, courseId: string, lessonId: string, position: Pending["position"]) =>
  transaction("pending", "readwrite", (store) => store.add({ operationId: crypto.randomUUID(), userId, courseId, lessonId, kind: "position", position, recordedAt: new Date().toISOString(), createdAt: Date.now() }));
export const queueCompletion = (userId: string, courseId: string, lessonId: string) =>
  transaction("pending", "readwrite", (store) => store.add({ operationId: crypto.randomUUID(), userId, courseId, lessonId, kind: "complete", recordedAt: new Date().toISOString(), createdAt: Date.now() }));

/** How many queued items would be lost if this account's data were removed now. */
export const countUnsynced = async (userId: string): Promise<number> =>
  (await ownPending(userId)).length + (await ownPractice(userId)).length;

// Saves that have not finished: each may still end up in the queue, so logout waits for them before it counts
// what would be lost (Go: a WaitGroup with a timeout). `wipes` stops a save that outlived the wait from writing
// the account's data back onto the device.
const openSaves = new Set<Promise<unknown>>();
let wipes = 0;

/** Sends a study write and queues it when the server cannot be reached. Resolves to null when it was queued. */
export const saveOrQueue = <T>(userId: string | undefined, send: Promise<T>, queue: () => Promise<unknown>): Promise<T | null> => {
  const startedAt = wipes;
  const save = send.catch(async (error: unknown) => {
    if (!userId || !isUnreachable(error)) throw error;
    if (startedAt === wipes) await queue();
    return null;
  });
  openSaves.add(save);
  const done = () => { openSaves.delete(save); };
  save.then(done, done);
  return save;
};

export const settleSaves = async (timeoutMs = 5_000): Promise<void> => {
  let timer: number | undefined;
  await Promise.race([Promise.allSettled([...openSaves]), new Promise((resolve) => { timer = window.setTimeout(resolve, timeoutMs); })]);
  window.clearTimeout(timer);
};

// One run at a time per queue, so two triggers cannot report or count the same item twice. A later
// caller runs after the earlier one (instead of joining it) to include items queued in between.
const queues = new Map<string, Promise<number>>();
const serialized = (name: string, run: () => Promise<number>): Promise<number> => {
  const next = (queues.get(name) ?? Promise.resolve(0)).catch(() => 0).then(run);
  queues.set(name, next);
  return next;
};

// Queued work is only ever sent with the tokens of the account that created it.
const canSendAs = (userId: string) => hasStoredSession() && offlineProfile()?.id === userId;

// Keeps a synced completion visible if the connection drops again before the outline is reloaded.
const commitCompletion = async (userId: string, courseId: string, lessonId: string) => {
  const outlineId = key(userId, "outline", courseId);
  const outline = await get<CourseOutline>(outlineId);
  if (outline) {
    const updated = withCompletions(outline, new Set([lessonId]));
    delete updated.pendingLessonIds;
    await put(updated, outlineId);
  }
  const lessonKey = key(userId, "lesson", courseId, lessonId);
  const lesson = await get<LessonView>(lessonKey);
  if (lesson) await put({ ...lesson, state: "COMPLETED" }, lessonKey);
};

const describeOperation = async (userId: string, item: Pending): Promise<string> => {
  const outline = await get<CourseOutline>(key(userId, "outline", item.courseId));
  const title = outline?.chapters.flatMap((chapter) => chapter.lessons).find((lesson) => lesson.lessonId === item.lessonId)?.title;
  const lesson = title ? `“${title}”` : "a lesson";
  return item.kind === "complete" ? `Marking ${lesson} as complete was not saved` : `Your place in ${lesson} was not saved`;
};

type LearningResult = { operationId: string; status: SyncStatus; previousStatus?: SyncStatus | null; code: string | null };

export const syncOffline = (userId: string): Promise<number> => serialized(`learning:${userId}`, async () => {
  const own = (await ownPending(userId)).sort((a, b) => a.createdAt - b.createdAt);
  let synced = 0;
  let removed = 0;
  for (let index = 0; index < own.length && canSendAs(userId); index += 100) {
    const batch = own.slice(index, index + 100);
    try {
      const response = await apiJson<{ results: LearningResult[] }>("/learning/sync", { method: "POST", json: { operations: batch.map((item) => ({ operationId: item.operationId, type: item.kind === "complete" ? "COMPLETE_LESSON" : "SAVE_POSITION", courseId: item.courseId, lessonId: item.lessonId, positionSeconds: item.position?.positionSeconds ?? null, positionPercent: item.position?.positionPercent ?? null, recordedAt: item.recordedAt })) } });
      for (const result of response.results) {
        const item = batch.find((entry) => entry.operationId === result.operationId);
        if (item?.id === undefined) continue;
        // A resend of a rejected operation answers DUPLICATE, but it is still not saved.
        const rejected = result.status === "REJECTED" || (result.status === "DUPLICATE" && result.previousStatus === "REJECTED");
        if (rejected && RETRY_LATER.has(result.code ?? "")) continue;
        const id = item.id;
        if (rejected) addNotice(userId, `${await describeOperation(userId, item)}: ${reason(result.code)}.`);
        else {
          if (item.kind === "complete") await commitCompletion(userId, item.courseId, item.lessonId);
          synced++;
        }
        await transaction("pending", "readwrite", (store) => store.delete(id));
        removed++;
      }
    } catch (error) { if (isUnreachable(error)) break; /* Preserve queued writes for a later retry. */ }
  }
  if (removed > 0) emitChange();
  return synced;
});

// Refused records are removed from the queue; remembered here so the practice screen does not call them synced.
const refusedPractice = new Set<string>();

// Records the server is not taking yet because their course is unavailable; they stay queued.
const heldPractice = new Set<string>();

export type PracticeRecordState = "waiting" | "held" | "synced" | "refused";

/** What became of one practice record saved on this device. */
export const practiceRecordState = async (userId: string, localAttemptId: string): Promise<PracticeRecordState> => {
  if (refusedPractice.has(localAttemptId)) return "refused";
  if (!(await ownPractice(userId)).some((item) => item.localAttemptId === localAttemptId)) return "synced";
  return heldPractice.has(localAttemptId) ? "held" : "waiting";
};

export const syncPractice = (userId: string): Promise<number> => serialized(`practice:${userId}`, async () => {
  const own = await ownPractice(userId);
  let synced = 0;
  let removed = 0;
  let held = false;
  for (let index = 0; index < own.length && canSendAs(userId); index += 100) {
    const batch = own.slice(index, index + 100);
    try {
      const response = await apiJson<{ results: Array<{ localAttemptId: string; status: SyncStatus; code?: string | null }> }>("/offline/sync", { method: "POST", json: { items: batch.map(({ localAttemptId, assessmentId, score, startedAt, completedAt }) => ({ localAttemptId, assessmentId, score, startedAt, completedAt })) } });
      for (const result of response.results) {
        const item = batch.find((entry) => entry.localAttemptId === result.localAttemptId);
        if (item?.id === undefined) continue;
        const rejected = result.status === "REJECTED";
        if (result.code === "COURSE_NOT_AVAILABLE") {
          heldPractice.add(item.localAttemptId);
          held = true;
        }
        if (rejected && RETRY_LATER.has(result.code ?? "")) continue;
        const id = item.id;
        if (rejected) {
          refusedPractice.add(item.localAttemptId);
          const title = (await get<PracticePackage>(key(userId, "practice", item.assessmentId)))?.title;
          addNotice(userId, `A practice result${title ? ` for “${title}”` : ""} was not saved: ${reason(result.code ?? null)}.`);
        } else synced++;
        await transaction("practicePending", "readwrite", (store) => store.delete(id));
        removed++;
      }
    } catch (error) { if (isUnreachable(error)) break; }
  }
  if (removed > 0 || held) emitChange();
  return synced;
});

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

export const clearOfflineAccount = async (userId: string): Promise<void> => {
  wipes++;
  localStorage.removeItem(noticeKey(userId));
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

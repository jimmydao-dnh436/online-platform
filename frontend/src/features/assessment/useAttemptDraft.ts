import { useCallback, useEffect, useRef, useState } from "react";
import { getAttempt, saveDraft, type AttemptDetail } from "../../services/assessmentService";
import { ApiError, isCode } from "../../services/errors";

export type SaveStatus = "saved" | "saving" | "offline" | "failed";
/** Why the server no longer accepts answers for this attempt. */
export type ClosedReason = "expired" | "submitted";
/** "changed": saved, but another tab or device had changed answers that are now shown here. */
export type SaveResult = "saved" | "changed" | "closed" | "failed";

type Answers = Record<string, string>;

const DEBOUNCE_MS = 1_000;
const MAX_WAIT_MS = 5_000; // continuous typing is still saved this often
const RETRY_MS = 5_000;

const serverAnswers = (attempt: AttemptDetail): Answers =>
  Object.fromEntries(attempt.questions.map((q) => [q.id, q.savedAnswer ?? ""]));

const readEdits = (storageKey: string): Answers => {
  try {
    const value: unknown = JSON.parse(sessionStorage.getItem(storageKey) ?? "{}");
    return Object.fromEntries(Object.entries(value ?? {}).filter((entry): entry is [string, string] => typeof entry[1] === "string"));
  } catch {
    return {};
  }
};

/**
 * Autosave of one open attempt (Go: a single writer goroutine with a debounce timer). Only answers the server has not
 * confirmed are kept in sessionStorage, so a reload never puts an old copy over a newer draft from another device.
 * On a revision conflict the unsaved answers typed here win and every other answer is taken from the server.
 */
export const useAttemptDraft = (attempt: AttemptDetail, storageKey: string) => {
  const { attemptId, deadlineAt } = attempt;
  const [initial] = useState(() => {
    const server = serverAnswers(attempt);
    const edits = Object.fromEntries(Object.entries(readEdits(storageKey)).filter(([id, value]) => id in server && value !== server[id]));
    return { server, edits, ids: Object.keys(server) };
  });
  const server = useRef<Answers>(initial.server);
  const edits = useRef<Answers>(initial.edits);
  const revision = useRef(attempt.draftRevision);
  const offset = useRef(0);
  const inFlight = useRef<Promise<SaveResult> | null>(null);
  const timing = useRef({ changedAt: 0, dirtySince: 0, retryAt: 0 });
  const paused = useRef(false);
  const stopped = useRef(false);
  const [answers, setAnswers] = useState<Answers>(() => ({ ...initial.server, ...initial.edits }));
  const [status, setStatus] = useState<SaveStatus>(() => (Object.keys(initial.edits).length > 0 ? "saving" : "saved"));
  const [clockOffset, setClockOffset] = useState(0);
  const [closed, setClosed] = useState<ClosedReason | null>(null);

  const persist = useCallback(() => {
    if (Object.keys(edits.current).length > 0) sessionStorage.setItem(storageKey, JSON.stringify(edits.current));
    else sessionStorage.removeItem(storageKey);
  }, [storageKey]);

  const close = useCallback((reason: ClosedReason) => {
    stopped.current = true;
    setClosed(reason);
  }, []);

  const push = useCallback(async (keepalive: boolean): Promise<SaveResult> => {
    let changed = false;
    setStatus("saving");
    try {
      for (let round = 0; round < 3; round++) {
        const sent: Answers = { ...server.current, ...edits.current };
        try {
          const saved = await saveDraft(attemptId, { revision: revision.current, answers: initial.ids.map((id) => ({ questionId: id, answerText: sent[id] })) }, keepalive);
          revision.current = saved.revision;
          // savedAt is server time. Read after the response, so the estimate is never ahead of the server.
          offset.current = Date.parse(saved.savedAt) - Date.now();
          setClockOffset(offset.current);
          server.current = sent;
          edits.current = Object.fromEntries(Object.entries(edits.current).filter(([id, value]) => value !== sent[id]));
          persist();
          timing.current.retryAt = 0;
          const clean = Object.keys(edits.current).length === 0;
          timing.current.dirtySince = clean ? 0 : Date.now();
          if (clean) setStatus("saved");
          return changed ? "changed" : "saved";
        } catch (error) {
          if (!isCode(error, "DRAFT_REVISION_CONFLICT")) throw error;
          const fresh = await getAttempt(attemptId);
          if (fresh.status !== "IN_PROGRESS") { close("submitted"); return "closed"; }
          const latest = serverAnswers(fresh);
          if (initial.ids.some((id) => !(id in edits.current) && latest[id] !== server.current[id])) changed = true;
          revision.current = fresh.draftRevision;
          server.current = latest;
          setAnswers({ ...latest, ...edits.current });
        }
      }
      throw new ApiError({ status: 409, code: "DRAFT_REVISION_CONFLICT", detail: "The draft keeps changing." });
    } catch (error) {
      if (isCode(error, "ATTEMPT_EXPIRED")) { close("expired"); return "closed"; }
      if (isCode(error, "ATTEMPT_NOT_IN_PROGRESS")) { close("submitted"); return "closed"; }
      const httpStatus = error instanceof ApiError ? error.status : 0;
      const retryable = httpStatus === 0 || httpStatus === 409 || httpStatus === 429 || httpStatus >= 500;
      timing.current.retryAt = retryable ? Date.now() + RETRY_MS : Number.POSITIVE_INFINITY;
      // Nothing is at risk when the failed request carried no unsaved answer (the clock check on opening).
      setStatus(Object.keys(edits.current).length === 0 ? "saved" : httpStatus === 0 ? "offline" : "failed");
      return "failed";
    }
  }, [attemptId, close, initial.ids, persist]);

  /** Sends the current answers now; requests run one at a time because each needs the previous revision. */
  const save = useCallback(async (keepalive = false): Promise<SaveResult> => {
    while (inFlight.current) await inFlight.current;
    if (stopped.current) return "closed";
    const request = push(keepalive);
    inFlight.current = request;
    try { return await request; } finally { inFlight.current = null; }
  }, [push]);

  const setAnswer = useCallback((questionId: string, value: string) => {
    edits.current = { ...edits.current, [questionId]: value };
    persist();
    const now = Date.now();
    timing.current.changedAt = now;
    timing.current.dirtySince ||= now;
    if (timing.current.retryAt === Number.POSITIVE_INFINITY) timing.current.retryAt = 0;
    setAnswers((old) => ({ ...old, [questionId]: value }));
    setStatus((current) => (current === "saved" ? "saving" : current));
  }, [persist]);

  useEffect(() => {
    const idle = () => !paused.current && !stopped.current && !inFlight.current && Object.keys(edits.current).length > 0;
    const tick = () => {
      const now = Date.now();
      const { changedAt, dirtySince, retryAt } = timing.current;
      if (idle() && now >= retryAt && (now - changedAt >= DEBOUNCE_MS || now - dirtySince >= MAX_WAIT_MS)) void save();
    };
    const flush = () => { if (idle()) void save(true); };
    const onVisibility = () => { if (document.visibilityState === "hidden") flush(); };
    const onOnline = () => { timing.current.retryAt = 0; };
    const onOffline = () => { if (Object.keys(edits.current).length > 0) setStatus("offline"); };
    const timer = window.setInterval(tick, 250);
    document.addEventListener("visibilitychange", onVisibility);
    window.addEventListener("pagehide", flush);
    window.addEventListener("online", onOnline);
    window.addEventListener("offline", onOffline);
    return () => {
      window.clearInterval(timer);
      document.removeEventListener("visibilitychange", onVisibility);
      window.removeEventListener("pagehide", flush);
      window.removeEventListener("online", onOnline);
      window.removeEventListener("offline", onOffline);
      flush(); // leaving through an in-app link
    };
  }, [save]);

  // A timed attempt saves once on opening: the answer carries the server time that corrects a wrong device clock.
  useEffect(() => {
    if (!deadlineAt) return;
    const sync = window.setTimeout(() => void save(), 0);
    return () => window.clearTimeout(sync);
  }, [deadlineAt, save]);

  const serverNow = useCallback(() => Date.now() + offset.current, []);
  const snapshot = useCallback(() => initial.ids.map((id) => ({ questionId: id, answerText: { ...server.current, ...edits.current }[id] })), [initial.ids]);
  /** Stops autosave while a submit is in progress. */
  const setPaused = useCallback((value: boolean) => { paused.current = value; }, []);
  /** The attempt was submitted from here: nothing is left to save. */
  const finish = useCallback(() => {
    stopped.current = true;
    sessionStorage.removeItem(storageKey);
  }, [storageKey]);

  return { answers, setAnswer, status, closed, close, clockOffset, serverNow, save, snapshot, setPaused, finish };
};

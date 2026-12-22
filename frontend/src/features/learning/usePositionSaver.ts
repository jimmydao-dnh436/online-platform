import { useCallback, useEffect, useRef, useState } from "react";
import { savePosition, type LessonProgress } from "../../services/learningService";
import { isUnreachable, queuePosition } from "../../services/offlineLearning";

/** "device": the server could not be reached, so the position is queued on this device. */
export type SaveStatus = "idle" | "saving" | "saved" | "device" | "error";

// While a video plays, timeupdate fires several times per second; writing on each one would flood
// the API. A write at most every 15 s plus one on pause/end/leave loses little and stays cheap.
const MIN_INTERVAL_MS = 15_000;

/**
 * Saves the video position of one lesson: throttled while playing, immediately on pause/end, and
 * with `keepalive` when the lesson is left or the page is hidden/closed (pagehide), so the last
 * seconds survive a tab close. Mount it under a `key={lessonId}` parent so each lesson starts clean.
 */
export const usePositionSaver = (
  courseId: string,
  lessonId: string,
  userId: string | undefined,
  onSaved: (result: LessonProgress) => void,
) => {
  const [status, setStatus] = useState<SaveStatus>("idle");
  const latest = useRef<number | null>(null);
  const lastSent = useRef<number | null>(null);
  const lastSentAt = useRef(0);
  const onSavedRef = useRef(onSaved);

  useEffect(() => {
    onSavedRef.current = onSaved;
  });

  // `silent` skips state updates: used while unmounting, when there is no UI left to update.
  const flush = useCallback(
    (keepalive: boolean, silent: boolean) => {
      const seconds = latest.current;
      if (seconds === null || seconds === lastSent.current) return;
      lastSent.current = seconds;
      lastSentAt.current = Date.now();
      if (!silent) setStatus("saving");
      savePosition(courseId, lessonId, { positionSeconds: seconds }, keepalive).then(
        (result) => {
          if (!silent) setStatus("saved");
          onSavedRef.current(result);
        },
        (error) => {
          if (userId && isUnreachable(error)) {
            void queuePosition(userId, courseId, lessonId, { positionSeconds: seconds }).then(
              () => { if (!silent) setStatus("device"); },
              () => { lastSent.current = null; if (!silent) setStatus("error"); },
            );
            return;
          }
          // Forget the failed value so the next event retries it.
          lastSent.current = null;
          if (!silent) setStatus("error");
        },
      );
    },
    [courseId, lessonId, userId],
  );

  useEffect(() => {
    const onPageHide = () => flush(true, true);
    window.addEventListener("pagehide", onPageHide);
    return () => {
      window.removeEventListener("pagehide", onPageHide);
      flush(true, true); // leaving the lesson inside the SPA
    };
  }, [flush]);

  const onTime = (seconds: number) => {
    latest.current = seconds;
    if (Date.now() - lastSentAt.current >= MIN_INTERVAL_MS) flush(false, false);
  };
  const onNow = (seconds: number) => {
    latest.current = seconds;
    flush(false, false);
  };

  return { status, onTime, onPause: onNow, onEnded: onNow };
};

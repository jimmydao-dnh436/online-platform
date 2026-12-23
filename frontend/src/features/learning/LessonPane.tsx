import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import Button from "../../components/ui/Button";
import ErrorMessage from "../../components/ui/ErrorMessage";
import Spinner from "../../components/ui/Spinner";
import { useToast } from "../../components/ui/useToast";
import { useAsync } from "../../hooks/useAsync";
import {
  completeLesson,
  learningErrorMessage,
  openLesson,
  savePosition,
  type LessonState,
  type Progress,
} from "../../services/learningService";
import { ApiError } from "../../services/errors";
import { CONTENT_TYPE_LABELS, formatDuration } from "../catalog/format";
import LessonMaterial from "./LessonMaterial";
import { usePositionSaver } from "./usePositionSaver";
import { cachedLesson, onOfflineChange, queueCompletion, queuePosition, saveOrQueue } from "../../services/offlineLearning";
import { useAuth } from "../../useAuth";

interface LessonPaneProps {
  courseId: string;
  lessonId: string;
  /** State of any lesson from the outline; used to disable Next while the next lesson is locked. */
  stateOf: (lessonId: string) => LessonState | undefined;
  onNavigate: (lessonId: string) => void;
  /** Called with the fresh course progress after a save or completion; `reloadOutline` when lesson states changed. */
  onProgress: (progress: Progress, reloadOutline: boolean) => void;
  /** True while this lesson's completion is stored on the device and not yet on the server. */
  pendingSync: boolean;
  /** Called after a completion was stored on the device, so the outline can show it. */
  onQueued: () => void;
}

// Mounted with key={lessonId} by Player, so all local state (saving, completion) resets per lesson.
const LessonPane = ({ courseId, lessonId, stateOf, onNavigate, onProgress, pendingSync, onQueued }: LessonPaneProps) => {
  const toast = useToast();
  const { user } = useAuth();
  const lesson = useAsync((signal) => user ? cachedLesson(user.id, courseId, lessonId, signal) : openLesson(courseId, lessonId, signal), [courseId, lessonId, user?.id]);
  const [completing, setCompleting] = useState(false);
  const [completed, setCompleted] = useState(false);
  const [queued, setQueued] = useState(false);

  // A sync may have accepted or refused the queued completion: read the lesson again.
  const { reload } = lesson;
  useEffect(() => onOfflineChange(() => { setQueued(false); reload(); }), [reload]);

  // Saving the position can itself finish the lesson (the server completes it near the end of the
  // video). The opened `lesson` data is a snapshot from before that, so remember the new state
  // locally; otherwise "Mark complete" would stay clickable for an already completed lesson.
  const saver = usePositionSaver(courseId, lessonId, user?.id, (result) => {
    const nowCompleted = result.state === "COMPLETED";
    if (nowCompleted) setCompleted(true);
    onProgress(result.courseProgress, nowCompleted);
  });

  if (lesson.loading && !lesson.data) {
    return <Spinner size={28} label="Loading lesson" />;
  }
  if (lesson.error || !lesson.data) {
    return (
      <div className="flex flex-col gap-3">
        <ErrorMessage error={lesson.error} onRetry={lesson.reload} />
        {/* Without ?lesson the player resumes at the first lesson not yet completed. */}
        <Link to={`/learn/${courseId}`} className="text-blue-700 underline">
          Back to the course
        </Link>
      </div>
    );
  }

  const view = lesson.data;
  const waitingToSync = queued || pendingSync;
  const isCompleted = waitingToSync || completed || view.state === "COMPLETED";
  const nextLocked = view.nextLessonId ? stateOf(view.nextLessonId) === "LOCKED" : false;

  const markComplete = async () => {
    setCompleting(true);
    try {
      const result = await saveOrQueue(user?.id, completeLesson(courseId, lessonId), () => queueCompletion(user!.id, courseId, lessonId));
      if (!result) {
        setQueued(true);
        onQueued();
        toast.show("Completion saved on this device. It will sync when you reconnect.", "success");
        return;
      }
      setCompleted(true);
      onProgress(result.courseProgress, true);
      toast.show("Lesson marked as complete.", "success");
    } catch (err) {
      // Anything that is not an API answer comes from writing to the device database.
      toast.show(err instanceof ApiError ? learningErrorMessage(err) : "Could not save the completion on this device. Try again when you are connected.", "error");
    } finally {
      setCompleting(false);
    }
  };

  // Reading a text or document body to the end is its "watched to the end": the server completes a
  // document or slides lesson at its read threshold and only records the position for a text one.
  // A failed save is not shown: "Mark complete" is still there, and the next scroll to the end retries.
  const readToEnd = () => {
    const position = { positionPercent: 100 };
    saveOrQueue(user?.id, savePosition(courseId, lessonId, position), () => queuePosition(user!.id, courseId, lessonId, position)).then(
      (result) => {
        if (!result) return;
        const nowCompleted = result.state === "COMPLETED";
        if (nowCompleted) setCompleted(true);
        onProgress(result.courseProgress, nowCompleted);
      },
      () => undefined,
    );
  };

  const duration = formatDuration(view.durationSeconds);
  const saveText = { idle: "", saving: "Saving position…", saved: "Position saved.", device: "Saved on this device. It will sync when you reconnect.", error: "Could not save your position." }[saver.status];

  return (
    <article aria-labelledby="lesson-title" className="flex flex-col gap-4">
      <header>
        <h2 id="lesson-title" className="text-2xl font-bold text-gray-900 break-words">{view.title}</h2>
        <p className="text-sm text-gray-700">
          {CONTENT_TYPE_LABELS[view.type] ?? view.type}
          {duration && ` · ${duration}`}
        </p>
      </header>

      {!navigator.onLine && view.type !== "TEXT" && <p role="status" className="rounded-xl border border-amber-200 bg-amber-50 p-4 text-sm text-amber-950">This lesson uses external media and needs a connection. Reading lessons saved on this device remain available offline.</p>}

      <LessonMaterial
        type={view.type}
        title={view.title}
        contentUrl={view.contentUrl}
        text={view.content}
        onReadToEnd={view.type !== "VIDEO" && !isCompleted ? readToEnd : undefined}
        video={{
          startAtSeconds: view.positionSeconds ?? 0,
          onTime: saver.onTime,
          onPause: saver.onPause,
          onEnded: saver.onEnded,
        }}
      />

      <p aria-live="polite" className="min-h-5 text-sm text-gray-700">{saveText}</p>

      <div className="flex flex-wrap items-center gap-3">
        <Button
          variant="secondary"
          disabled={!view.previousLessonId}
          onClick={() => view.previousLessonId && onNavigate(view.previousLessonId)}
        >
          Previous lesson
        </Button>
        {isCompleted ? (
          <span className={`rounded-full px-3 py-1 text-sm font-medium ${waitingToSync ? "bg-amber-100 text-amber-950" : "bg-green-100 text-green-900"}`}>
            {waitingToSync ? "Completed · waiting to sync" : "Completed"}
          </span>
        ) : (
          <Button loading={completing} onClick={() => void markComplete()}>Mark complete</Button>
        )}
        <Button
          // Once this lesson is done, moving on becomes the primary action.
          variant={isCompleted && view.nextLessonId && !nextLocked ? "primary" : "secondary"}
          disabled={!view.nextLessonId || nextLocked}
          onClick={() => view.nextLessonId && onNavigate(view.nextLessonId)}
        >
          Next lesson
        </Button>
        {nextLocked && <span className="text-sm text-gray-700">Complete this lesson to unlock the next one.</span>}
      </div>
    </article>
  );
};

export default LessonPane;

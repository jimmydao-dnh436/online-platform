import { useState } from "react";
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
  type LessonState,
  type Progress,
} from "../../services/learningService";
import { CONTENT_TYPE_LABELS, formatDuration } from "../catalog/format";
import LessonMaterial from "./LessonMaterial";
import { usePositionSaver } from "./usePositionSaver";

interface LessonPaneProps {
  courseId: string;
  lessonId: string;
  /** State of any lesson from the outline; used to disable Next while the next lesson is locked. */
  stateOf: (lessonId: string) => LessonState | undefined;
  onNavigate: (lessonId: string) => void;
  /** Called with the fresh course progress after a save or completion; `reloadOutline` when lesson states changed. */
  onProgress: (progress: Progress, reloadOutline: boolean) => void;
}

// Mounted with key={lessonId} by Player, so all local state (saving, completion) resets per lesson.
const LessonPane = ({ courseId, lessonId, stateOf, onNavigate, onProgress }: LessonPaneProps) => {
  const toast = useToast();
  const lesson = useAsync((signal) => openLesson(courseId, lessonId, signal), [courseId, lessonId]);
  const [completing, setCompleting] = useState(false);
  const [completed, setCompleted] = useState(false);

  // Saving the position can itself finish the lesson (the server completes it near the end of the
  // video). The opened `lesson` data is a snapshot from before that, so remember the new state
  // locally; otherwise "Mark complete" would stay clickable for an already completed lesson.
  const saver = usePositionSaver(courseId, lessonId, (result) => {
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
  const isCompleted = completed || view.state === "COMPLETED";
  const nextLocked = view.nextLessonId ? stateOf(view.nextLessonId) === "LOCKED" : false;

  const markComplete = async () => {
    setCompleting(true);
    try {
      const result = await completeLesson(courseId, lessonId);
      setCompleted(true);
      onProgress(result.courseProgress, true);
      toast.show("Lesson marked as complete.", "success");
    } catch (err) {
      toast.show(learningErrorMessage(err), "error");
    } finally {
      setCompleting(false);
    }
  };

  const duration = formatDuration(view.durationSeconds);
  const saveText = { idle: "", saving: "Saving position…", saved: "Position saved.", error: "Could not save your position." }[saver.status];

  return (
    <article aria-labelledby="lesson-title" className="flex flex-col gap-4">
      <header>
        <h2 id="lesson-title" className="text-2xl font-bold text-gray-900 break-words">{view.title}</h2>
        <p className="text-sm text-gray-700">
          {CONTENT_TYPE_LABELS[view.type] ?? view.type}
          {duration && ` · ${duration}`}
        </p>
      </header>

      <LessonMaterial
        type={view.type}
        title={view.title}
        contentUrl={view.contentUrl}
        text={view.content}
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
          Previous
        </Button>
        {isCompleted ? (
          <span className="rounded-full bg-green-100 px-3 py-1 text-sm font-medium text-green-900">Completed</span>
        ) : (
          <Button loading={completing} onClick={() => void markComplete()}>Mark complete</Button>
        )}
        <Button
          variant="secondary"
          disabled={!view.nextLessonId || nextLocked}
          onClick={() => view.nextLessonId && onNavigate(view.nextLessonId)}
        >
          Next
        </Button>
        {nextLocked && <span className="text-sm text-gray-700">Complete this lesson to unlock the next one.</span>}
      </div>
    </article>
  );
};

export default LessonPane;

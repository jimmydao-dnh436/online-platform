import type { SyntheticEvent } from "react";
import { safeHttpUrl } from "../../lib/safeUrl";
import EndOfContentSentinel from "./EndOfContentSentinel";

// File extensions a <video> element can play natively. Other URLs (YouTube pages, LMS links) are
// offered as a link instead of being embedded, so no third-party page is framed.
const VIDEO_FILE = /\.(mp4|webm|ogg|m4v|mov)$/i;

const isVideoFile = (url: string): boolean => {
  try {
    return VIDEO_FILE.test(new URL(url).pathname);
  } catch {
    return false;
  }
};

export interface VideoHandlers {
  /** Where playback should start, in whole seconds (the saved position). */
  startAtSeconds: number;
  onTime: (seconds: number) => void;
  onPause: (seconds: number) => void;
  onEnded: (seconds: number) => void;
}

interface LessonMaterialProps {
  type: string;
  title: string;
  contentUrl: string | null | undefined;
  text: string | null | undefined;
  video: VideoHandlers;
  /** Called once when the end of the text body is reached (not used for video). */
  onReadToEnd?: () => void;
}

const LINK_CLASS = "text-blue-700 underline break-all";

// The link label says what the learner is about to open.
const LINK_LABELS: Record<string, string> = {
  VIDEO: "Open video",
  DOCUMENT: "Open document",
  SLIDES: "Open document",
};

const LessonMaterial = ({ type, title, contentUrl, text, video, onReadToEnd }: LessonMaterialProps) => {
  const url = safeHttpUrl(contentUrl);

  if (url && type === "VIDEO" && isVideoFile(url)) {
    const time = (event: SyntheticEvent<HTMLVideoElement>) => Math.floor(event.currentTarget.currentTime);
    return (
      <video
        controls
        preload="metadata"
        src={url}
        aria-label={title}
        className="w-full rounded-lg bg-black"
        onLoadedMetadata={(event) => {
          const el = event.currentTarget;
          // Resume only inside the media, otherwise a stale position would jump to the very end.
          if (video.startAtSeconds > 0 && video.startAtSeconds < el.duration) {
            el.currentTime = video.startAtSeconds;
          }
        }}
        onTimeUpdate={(event) => video.onTime(time(event))}
        onPause={(event) => video.onPause(time(event))}
        onEnded={(event) => video.onEnded(time(event))}
      />
    );
  }

  if (!url && !text) {
    return (
      <p className="rounded-lg border border-dashed border-gray-300 bg-gray-50 p-4 text-gray-700">
        The instructor has not added material to this lesson yet.
      </p>
    );
  }

  return (
    <div className="flex flex-col gap-4">
      {url && (
        <p className="text-gray-900">
          <a href={url} target="_blank" rel="noopener noreferrer" className={LINK_CLASS}>
            {LINK_LABELS[type] ?? "Open link"}
            <span className="sr-only"> (opens in a new tab)</span>
          </a>
        </p>
      )}
      {text && (
        // Plain text node: React escapes it, so instructor-authored content can never inject markup.
        <div className="whitespace-pre-wrap break-words text-gray-900">{text}</div>
      )}
      {text && onReadToEnd && <EndOfContentSentinel onReached={onReadToEnd} />}
    </div>
  );
};

export default LessonMaterial;

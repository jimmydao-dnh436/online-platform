import type { SyntheticEvent } from "react";
import { safeHttpUrl } from "../../lib/safeUrl";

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
}

const LINK_CLASS = "text-blue-700 underline break-all";

const LessonMaterial = ({ type, title, contentUrl, text, video }: LessonMaterialProps) => {
  const url = safeHttpUrl(contentUrl);

  if (type === "TEXT" && text) {
    // Plain text node: React escapes it, so instructor-authored content can never inject markup.
    return <div className="whitespace-pre-wrap break-words text-gray-900">{text}</div>;
  }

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

  if (url) {
    return (
      <p className="text-gray-900">
        <a href={url} target="_blank" rel="noopener noreferrer" className={LINK_CLASS}>
          Open the lesson material (new tab)
        </a>
      </p>
    );
  }

  return (
    <p className="rounded-lg border border-dashed border-gray-300 bg-gray-50 p-4 text-gray-700">
      The material for this lesson is not available in the player yet.
    </p>
  );
};

export default LessonMaterial;

import type { CourseLevel } from "../../services/courseService";

export const LEVEL_LABELS: Record<CourseLevel, string> = {
  BEGINNER: "Beginner",
  INTERMEDIATE: "Intermediate",
  ADVANCED: "Advanced",
};

export const CONTENT_TYPE_LABELS: Record<string, string> = {
  VIDEO: "Video",
  TEXT: "Reading",
  DOCUMENT: "Document",
  SLIDES: "Slides",
};

/** "1h 05m", "12m" or "45s"; empty string when the duration is unknown. */
export const formatDuration = (seconds: number | null | undefined): string => {
  if (seconds === null || seconds === undefined || seconds <= 0) return "";
  if (seconds < 60) return `${seconds}s`;
  const minutes = Math.round(seconds / 60);
  if (minutes < 60) return `${minutes}m`;
  const hours = Math.floor(minutes / 60);
  return `${hours}h ${String(minutes % 60).padStart(2, "0")}m`;
};

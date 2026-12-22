// Plain-English words for every enum the API sends. Screens never print the raw value.

export const COURSE_STATUS_LABELS = { DRAFT: "Draft", PUBLISHED: "Published", HIDDEN: "Hidden" } as const;
export const COURSE_LEVEL_LABELS = { BEGINNER: "Beginner", INTERMEDIATE: "Intermediate", ADVANCED: "Advanced" } as const;
export const CONTENT_TYPE_LABELS: Record<string, string> = { VIDEO: "Video", TEXT: "Reading", DOCUMENT: "Document", SLIDES: "Slides" };
export const ENROLMENT_STATUS_LABELS = { ACTIVE: "In progress", COMPLETED: "Completed", DROPPED: "Left course" } as const;
export const ASSESSMENT_MODE_LABELS = { PRACTICE: "Practice", GRADED: "Graded" } as const;
export const ASSESSMENT_STATUS_LABELS = { DRAFT: "Draft", PUBLISHED: "Published" } as const;
export const ATTEMPT_STATUS_LABELS = { IN_PROGRESS: "In progress", SUBMITTED: "Waiting for grading", GRADED: "Graded" } as const;
export const QUESTION_TYPE_LABELS = { MULTIPLE_CHOICE: "Multiple choice", ESSAY: "Essay" } as const;
export const ACCOUNT_STATUS_LABELS = { ACTIVE: "Active", LOCKED: "Locked" } as const;
export const ROLE_LABELS: Record<string, string> = { USER: "Member", ADMIN: "Administrator" };
export const REPORT_STATUS_LABELS = { OPEN: "Open", RESOLVED: "Comment removed", DISMISSED: "Dismissed" } as const;
export const CATEGORY_STATUS_LABELS = { PUBLIC: "Public", PRIVATE: "Private" } as const;

export const AUDIT_ACTION_LABELS: Record<string, string> = {
  ACCOUNT_LOCKED: "Account locked",
  ACCOUNT_UNLOCKED: "Account unlocked",
  COURSE_HIDDEN: "Course hidden",
  COURSE_RESTORED: "Course restored",
  REPORT_RESOLVED: "Comment removed after a report",
  REPORT_DISMISSED: "Report dismissed",
  CATEGORY_CREATED: "Category created",
  CATEGORY_VISIBILITY_CHANGED: "Category visibility changed",
};

/** A value this file does not know yet still reads as words: "SOMETHING_NEW" becomes "Something new". */
export const labelFor = (labels: Readonly<Record<string, string>>, value: string): string =>
  labels[value] ?? (value.charAt(0) + value.slice(1).toLowerCase()).replaceAll("_", " ");

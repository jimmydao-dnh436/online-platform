import type { RouteObject } from "react-router-dom";

// Load assessment screens only when visited. The catalogue and home stay small for first-time visitors.
export const assessmentRoutes: RouteObject[] = [
  { path: "/learn/:courseId/assessments", lazy: async () => ({ Component: (await import("./AssessmentList")).default }) },
  { path: "/attempts/:attemptId", lazy: async () => ({ Component: (await import("./AttemptPage")).default }) },
  { path: "/attempts/:attemptId/result", lazy: async () => ({ Component: (await import("./ResultPage")).default }) },
  { path: "/instructor/courses/:courseId/assessments", lazy: async () => ({ Component: (await import("./InstructorAssessments")).default }) },
  { path: "/instructor/assessments/:assessmentId", lazy: async () => ({ Component: (await import("./AssessmentEditor")).default }) },
  { path: "/instructor/attempts/:attemptId/grade", lazy: async () => ({ Component: (await import("./GradingPage")).default }) },
  { path: "/instructor/courses/:courseId/assessments/:assessmentId/grading", lazy: async () => ({ Component: (await import("./GradingQueuePage")).default }) },
  { path: "/results", lazy: async () => ({ Component: (await import("./MyResultsPage")).default }) },
  { path: "/offline/practice/:assessmentId", lazy: async () => ({ Component: (await import("./OfflinePracticePage")).default }) },
];

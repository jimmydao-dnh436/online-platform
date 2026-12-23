import { expect, test, type Page, type Route } from "@playwright/test";

// Mocked API (no backend needed). Run: npx playwright test --config playwright.ui.config.ts 08-teaching
const ME = "00000000-0000-0000-0000-000000000001";
const OTHER = "00000000-0000-0000-0000-000000000002";
const AT = "2026-12-20T08:00:00Z";
const profile = { id: ME, username: "teacher", email: "teacher@example.org", displayName: "A teacher", platformRole: "USER", status: "ACTIVE", createdAt: AT };
const cors = { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" };

const reply = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: "application/json", headers: cors, body: JSON.stringify(body) });
const paged = (content: unknown[]) => ({ content, page: { size: 20, number: 0, totalElements: content.length, totalPages: content.length === 0 ? 0 : 1 } });

interface Call { method: string; path: string; query: URLSearchParams; route: Route }

/** Signs in and answers API calls with `handle`; a call it does not answer is recorded, so a test can forbid any. */
const mockApi = async (page: Page, handle: (call: Call) => Promise<void> | void | false, me = profile) => {
  const unexpected: string[] = [];
  await page.addInitScript(() => sessionStorage.setItem("accessToken", "test-token"));
  await page.route("**/api/v1/**", async (route) => {
    const method = route.request().method();
    if (method === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    const url = new URL(route.request().url());
    const path = url.pathname.replace(/^.*\/api\/v1/, "");
    if (path === "/auth/me") return reply(route, me);
    if (path === "/notifications/unread-count") return reply(route, { count: 0 });
    // Display settings are read on every page, by any signed-in user.
    if (path === "/me/preferences") return reply(route, { fontScale: 100, theme: "LIGHT", highContrast: false, revision: 0, updatedAt: null });
    if ((await handle({ method, path, query: url.searchParams, route })) !== false) return;
    unexpected.push(`${method} ${path}`);
    return reply(route, { code: "ACCESS_DENIED" }, 403);
  });
  return unexpected;
};

// --- Grading ----------------------------------------------------------------------------------

const grading = (version: number, points: number | null, feedback: string | null) => ({
  attemptId: "attempt-1", assessmentId: "assessment-1", assessmentTitle: "HTTP essay", courseId: "course-1",
  status: points === null ? "SUBMITTED" : "GRADED", totalScore: points ?? 0, maxPoints: 5, submittedAt: AT,
  studentId: OTHER, studentName: "Binh Le", studentUsername: "binh", version,
  details: [{ questionId: "essay-1", questionOrder: 1, questionType: "ESSAY", content: "Explain statelessness", studentAnswer: "No memory between requests.", correctAnswer: null, explanation: null, earnedPoints: points, maxPoints: 5, instructorFeedback: feedback }],
});
type GradeBody = { expectedVersion: number; grades: Array<{ questionId: string; earnedPoints: number; instructorFeedback: string }> };

test("grading sends the version it was typed against and keeps the input when someone else graded first", async ({ page }) => {
  let server = grading(3, null, null);
  const sent: GradeBody[] = [];
  await mockApi(page, ({ method, path, route }) => {
    if (path === "/attempts/attempt-1/grading") return reply(route, server);
    if (path === "/attempts/attempt-1/grade" && method === "PUT") {
      const body = route.request().postDataJSON() as GradeBody;
      sent.push(body);
      if (body.expectedVersion !== server.version) return reply(route, { code: "GRADE_VERSION_CONFLICT", currentVersion: server.version }, 409);
      server = grading(server.version + 1, body.grades[0].earnedPoints, body.grades[0].instructorFeedback);
      return reply(route, server);
    }
    return false;
  });

  await page.goto("/instructor/attempts/attempt-1/grade");
  await expect(page.getByRole("heading", { name: "HTTP essay" })).toBeVisible();
  await expect(page.getByText("Binh Le (@binh)")).toBeVisible();
  const points = page.getByLabel("Points (out of 5)");
  const feedback = page.getByLabel("Feedback");
  await points.fill("4");
  await feedback.fill("Clear answer");

  // Another grader saves while this one is still typing.
  server = grading(4, 2, "Needs an example");
  await page.getByRole("button", { name: "Save essay grades" }).click();
  await expect(page.getByRole("alert").filter({ hasText: "Someone else graded this attempt while you were working." })).toBeVisible();
  await expect(points).toHaveValue("4");
  await expect(feedback).toHaveValue("Clear answer");
  await expect(page.getByRole("button", { name: "Save essay grades" })).toBeDisabled();

  await page.getByRole("button", { name: "Reload their grades" }).click();
  await expect(page.getByText("Saved by the other grader:").locator("..")).toContainText("2 / 5 points · Needs an example");
  await expect(points).toHaveValue("4");
  await expect(feedback).toHaveValue("Clear answer");

  await page.getByRole("button", { name: "Save essay grades" }).click();
  await expect(page.getByText("Grades saved.")).toBeVisible();
  expect(sent.map((body) => body.expectedVersion)).toEqual([3, 4]);
  expect(sent[1].grades).toEqual([{ questionId: "essay-1", earnedPoints: 4, instructorFeedback: "Clear answer" }]);

  // The next save uses the version the last save returned.
  await points.fill("5");
  await page.getByRole("button", { name: "Save essay grades" }).click();
  await expect.poll(() => sent.map((body) => body.expectedVersion)).toEqual([3, 4, 5]);
});

// --- Teaching assistant -----------------------------------------------------------------------

const assisted = (canGrade: boolean) => ({ courseId: "course-1", title: "Web basics", slug: "web-basics", thumbnailUrl: null, status: "PUBLISHED", categoryName: "Web", ownerName: "An Owner", canGrade, addedAt: AT });
const sections = [{ id: "section-1", title: "Start", description: null, position: 1, lessons: [{ id: "lesson-1", title: "What is HTTP", description: null, contentType: "TEXT", contentUrl: null, content: "HTTP is a protocol.", durationSeconds: null, position: 1 }] }];
const summary = { id: "assessment-1", courseId: "course-1", lessonId: null, title: "HTTP essay", description: null, mode: "GRADED", status: "PUBLISHED", timeLimitMinutes: null, maxAttempts: 1, totalPoints: 5, createdAt: AT };
const attemptRow = (attemptId: string, studentId: string, studentName: string, studentUsername: string) =>
  ({ attemptId, assessmentId: "assessment-1", studentId, studentName, studentUsername, status: "SUBMITTED", offlineSync: false, score: 0, startedAt: AT, deadlineAt: null, submittedAt: AT });

// Only what the backend lets an assistant call; everything else lands in `unexpected`.
const assistantApi = (canGrade: boolean) => ({ method, path, route }: Call) => {
  if (path === "/instructor/assisted-courses") return reply(route, paged([assisted(canGrade)]));
  if (path === "/instructor/courses/course-1/sections" && method === "GET") return reply(route, sections);
  if (path === "/courses/course-1/announcements" && method === "GET") return reply(route, paged([]));
  if (!canGrade) return false;
  if (path === "/courses/course-1/assessments" && method === "GET") return reply(route, paged([summary]));
  if (path === "/assessments/assessment-1/attempts") return reply(route, paged([attemptRow("attempt-1", OTHER, "Binh Le", "binh"), attemptRow("attempt-own", ME, "A teacher", "teacher")]));
  if (path === "/attempts/attempt-1/grading") return reply(route, grading(0, null, null));
  if (path === "/attempts/attempt-1/grade" && method === "PUT") return reply(route, grading(1, (route.request().postDataJSON() as GradeBody).grades[0].earnedPoints, ""));
  return false;
};

test("a teaching assistant reads the course and grades without calling anything forbidden", async ({ page }) => {
  const unexpected = await mockApi(page, assistantApi(true));

  await page.goto("/instructor/assisted");
  await expect(page.getByText("Owner: An Owner · Web")).toBeVisible();
  await page.getByRole("link", { name: "Web basics" }).click();
  await expect(page.getByRole("heading", { name: "What is HTTP" })).toBeVisible();
  await page.getByRole("button", { name: "Show material of What is HTTP" }).click();
  await expect(page.getByText("HTTP is a protocol.")).toBeVisible();
  await expect(page.getByRole("button", { name: /add|edit|delete|publish|move/i })).toHaveCount(0);

  await page.getByRole("button", { name: "Grading" }).click();
  await page.getByRole("link", { name: "Grade submissions of HTTP essay" }).click();
  await expect(page.getByText("Your own attempt. Another grader has to grade it.")).toBeVisible();
  await expect(page.getByRole("link", { name: /the attempt of/ })).toHaveCount(1);
  await page.getByRole("link", { name: "Grade the attempt of Binh Le (@binh)" }).click();
  await page.getByLabel("Points (out of 5)").fill("3");
  await page.getByRole("button", { name: "Save essay grades" }).click();
  await expect(page.getByText("Grades saved.")).toBeVisible();
  await page.getByRole("link", { name: "← Submissions" }).click();
  await expect(page.getByRole("link", { name: "← Web basics" })).toBeVisible();
  expect(unexpected).toEqual([]);
});

test("an assistant without grading permission gets no grading tab and no assessment calls", async ({ page }) => {
  const unexpected = await mockApi(page, assistantApi(false));
  await page.goto("/instructor/assisted/course-1?tab=assessments");
  await expect(page.getByRole("heading", { name: "What is HTTP" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Grading" })).toHaveCount(0);
  expect(unexpected).toEqual([]);
});

// --- Course team ------------------------------------------------------------------------------

test("an owner adds an assistant by email or username and sees names, never account ids", async ({ page }) => {
  const course = { id: "course-1", title: "Web basics", subtitle: null, slug: "web-basics", description: null, requirements: null, thumbnailUrl: null, level: "BEGINNER", status: "DRAFT", categoryId: "category-1", categoryTitle: "Web", instructorId: ME, createdAt: AT, updatedAt: AT, publishedAt: null, version: 0, hiddenByAdmin: false };
  const members: unknown[] = [];
  const added: unknown[] = [];
  await mockApi(page, ({ method, path, route }) => {
    if (path === "/instructor/courses/course-1") return reply(route, course);
    if (path === "/instructor/courses/course-1/team" && method === "GET") return reply(route, { courseId: "course-1", ownerId: ME, members });
    if (path === "/instructor/courses/course-1/team" && method === "POST") {
      const body = route.request().postDataJSON() as { email?: string };
      added.push(body);
      if (body.email) return reply(route, { code: "TEAM_USER_ENROLLED" }, 409);
      const member = { userId: OTHER, canGrade: true, addedBy: ME, addedAt: AT, displayName: "Binh Le", username: "binh" };
      members.push(member);
      return reply(route, member, 201);
    }
    return false;
  });

  await page.goto("/instructor/courses/course-1?tab=team");
  const account = page.getByLabel("Email or username");
  await account.fill("learner@example.org");
  await page.getByRole("button", { name: "Add to team" }).click();
  await expect(page.getByText("A learner of this course, including one who completed it, cannot be added as an assistant.")).toBeVisible();

  await account.fill("@binh");
  await page.getByLabel("Can grade submissions").check();
  await page.getByRole("button", { name: "Add to team" }).click();
  await expect(page.getByText("Binh Le (@binh)")).toBeVisible();
  await expect(page.getByText(OTHER.slice(0, 8))).toHaveCount(0);
  expect(added).toEqual([{ email: "learner@example.org", canGrade: false }, { username: "binh", canGrade: true }]);
});

// --- My results -------------------------------------------------------------------------------

const history = (attemptId: string, assessmentId: string, assessmentTitle: string, extra: Record<string, unknown>) => ({
  attemptId, assessmentId, assessmentTitle, courseId: "course-1", courseTitle: "Web basics", type: "GRADED", status: "GRADED", offlineSync: false,
  score: 8, maxPoints: 10, startedAt: AT, submittedAt: AT, maxAttempts: 2, deadlineAt: null, ...extra,
});

test("my results resumes, shows a result with its title, retakes while attempts remain and explains a refusal", async ({ page }) => {
  const rows = [
    history("open-1", "quiz-open", "Open quiz", { status: "IN_PROGRESS", score: null, submittedAt: null }),
    history("done-1", "quiz-done", "Routing quiz", {}),
    history("used-1", "quiz-used", "Final exam", { maxAttempts: 1, status: "SUBMITTED", score: 3 }),
    history("offline-1", "quiz-offline", "Practice on the train", { type: "PRACTICE", offlineSync: true, score: null, maxAttempts: null }),
  ];
  let started = 0;
  await mockApi(page, ({ method, path, route }) => {
    if (path === "/me/attempts") return reply(route, paged(rows));
    if (path === "/attempts/open-1" && method === "GET") return reply(route, { attemptId: "open-1", assessmentId: "quiz-open", assessmentTitle: "Open quiz", courseId: "course-1", status: "IN_PROGRESS", startedAt: AT, deadlineAt: null, submittedAt: null, draftRevision: 0, questions: [] });
    if (path === "/attempts/done-1/result") return reply(route, { attemptId: "done-1", assessmentId: "quiz-done", assessmentTitle: "Routing quiz", courseId: "course-1", status: "GRADED", totalScore: 8, maxPoints: 10, submittedAt: AT, details: [] });
    if (path === "/attempts/used-1/result") return reply(route, { code: "ASSESSMENT_FORBIDDEN" }, 403);
    if (path === "/assessments/quiz-done/attempts" && method === "POST") {
      started++;
      return reply(route, { attemptId: "open-1", assessmentId: "quiz-done", status: "IN_PROGRESS" }, 201);
    }
    return false;
  });

  await page.goto("/results");
  await expect(page.getByText("8 / 10 points", { exact: true })).toBeVisible();
  await expect(page.getByText("3 / 10 points so far")).toBeVisible();
  await expect(page.getByText("No official score")).toBeVisible();
  await expect(page.getByRole("button", { name: /^Retake/ })).toHaveCount(1);
  await expect(page.getByRole("link", { name: "View result of Practice on the train" })).toHaveCount(0);

  await page.getByRole("link", { name: "Resume Open quiz" }).click();
  await expect(page.getByRole("heading", { name: "Open quiz" })).toBeVisible();
  await expect(page.getByRole("link", { name: "← Back to assessments" })).toHaveAttribute("href", "/learn/course-1/assessments");

  await page.goto("/results");
  await page.getByRole("link", { name: "View result of Routing quiz" }).click();
  await expect(page.getByText("Assessment result · Routing quiz")).toBeVisible();
  await expect(page.getByRole("link", { name: "← Back to assessments" })).toHaveAttribute("href", "/learn/course-1/assessments");

  await page.goto("/results");
  await page.getByRole("link", { name: "View result of Final exam" }).click();
  await expect(page.getByText("You can no longer open this attempt. This happens when you have left its course.")).toBeVisible();

  await page.goto("/results");
  await page.getByRole("button", { name: "Retake Routing quiz" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Start" }).click();
  await expect(page).toHaveURL(/\/attempts\/open-1$/);
  expect(started).toBe(1);
});

// --- Admin ------------------------------------------------------------------------------------

test("only a course hidden by an administrator can be restored", async ({ page }) => {
  const course = (id: string, title: string, hiddenByAdmin: boolean) => ({ id, title, status: "HIDDEN", ownerId: OTHER, ownerName: "An Owner", thumbnailUrl: null, hiddenByAdmin });
  await mockApi(page, ({ path, route }) => {
    if (path === "/admin/courses") return reply(route, paged([course("course-1", "Hidden by admin", true), course("course-2", "Hidden by owner", false)]));
    return false;
  }, { ...profile, platformRole: "ADMIN" });
  await page.goto("/admin/courses");
  await expect(page.getByRole("button", { name: "Restore course Hidden by admin" })).toBeVisible();
  await expect(page.getByRole("button", { name: "Restore course Hidden by owner" })).toHaveCount(0);
  await expect(page.getByText("Hidden by its owner")).toBeVisible();
});

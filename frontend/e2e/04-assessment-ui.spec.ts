import { expect, test, type Page, type Route } from "@playwright/test";

const profile = { id: "00000000-0000-0000-0000-000000000001", username: "learner", email: "learner@example.org", displayName: "A learner", platformRole: "USER", status: "ACTIVE", createdAt: "2026-12-01T00:00:00Z" };
const pageInfo = { number: 0, size: 20, totalElements: 1, totalPages: 1 };

test("learner can take a published assessment and see the result", async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem("accessToken", "test-token"));
  await page.route("**/api/v1/**", async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname;
    const method = route.request().method();
    if (method === "OPTIONS") return route.fulfill({ status: 204, headers: { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" } });
    let body: unknown;
    if (path.endsWith("/auth/me")) body = profile;
    else if (path.endsWith("/courses/course-1/assessments")) body = { content: [{ id: "assessment-1", courseId: "course-1", lessonId: null, title: "HTTP essentials", description: "Check the basics", mode: "PRACTICE", status: "PUBLISHED", timeLimitMinutes: null, maxAttempts: null, totalPoints: 1, createdAt: "2026-12-01T00:00:00Z" }], page: pageInfo };
    else if (path.endsWith("/assessments/assessment-1/attempts")) body = { attemptId: "attempt-1", assessmentId: "assessment-1", status: "IN_PROGRESS" };
    else if (path.endsWith("/attempts/attempt-1") && method === "GET") body = { attemptId: "attempt-1", assessmentId: "assessment-1", assessmentTitle: "HTTP essentials", courseId: "course-1", status: "IN_PROGRESS", startedAt: "2026-12-01T00:00:00Z", deadlineAt: null, submittedAt: null, draftRevision: 0, questions: [{ id: "question-1", questionOrder: 1, questionType: "MULTIPLE_CHOICE", content: "What protocol serves web pages?", optionsJson: '["HTTP","SMTP"]', points: 1, savedAnswer: null }] };
    else if (path.endsWith("/attempts/attempt-1/submit")) body = { attemptId: "attempt-1", status: "GRADED" };
    else if (path.endsWith("/attempts/attempt-1/result")) body = { attemptId: "attempt-1", assessmentId: "assessment-1", assessmentTitle: "HTTP essentials", courseId: "course-1", status: "GRADED", totalScore: 1, maxPoints: 1, submittedAt: "2026-12-01T00:01:00Z", details: [{ questionId: "question-1", questionOrder: 1, questionType: "MULTIPLE_CHOICE", content: "What protocol serves web pages?", studentAnswer: "HTTP", correctAnswer: "HTTP", explanation: "HTTP is used by the web.", earnedPoints: 1, maxPoints: 1, instructorFeedback: null }] };
    else return route.fulfill({ status: 404, body: "{}" });
    return route.fulfill({ status: 200, contentType: "application/json", headers: { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" }, body: JSON.stringify(body) });
  });

  await page.goto("/learn/course-1/assessments");
  await expect(page.getByRole("heading", { name: "HTTP essentials" })).toBeVisible();
  await page.getByRole("button", { name: /start or resume/i }).click();
  await expect(page.getByText("What protocol serves web pages?")).toBeVisible();
  await page.getByRole("radio", { name: "HTTP" }).check();
  await page.getByRole("button", { name: "Submit assessment" }).click();
  await page.getByRole("dialog").getByRole("button", { name: "Submit now" }).click();
  await expect(page.getByRole("heading", { name: "Attempt complete" })).toBeVisible();
  await expect(page.getByText("1 / 1 points")).toBeVisible();
});

test("saved practice opens offline and syncs after reconnect", async ({ page, context }) => {
  await page.addInitScript(() => sessionStorage.setItem("accessToken", "test-token"));
  let synced = false;
  await page.route("**/api/v1/**", async (route) => {
    const path = new URL(route.request().url()).pathname;
    const method = route.request().method();
    if (method === "OPTIONS") return route.fulfill({ status: 204, headers: { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" } });
    let body: unknown;
    if (path.endsWith("/auth/me")) body = profile;
    else if (path.endsWith("/courses/course-1/assessments")) body = { content: [{ id: "assessment-1", courseId: "course-1", lessonId: null, title: "HTTP essentials", description: "Check the basics", mode: "PRACTICE", status: "PUBLISHED", timeLimitMinutes: null, maxAttempts: null, totalPoints: 1, createdAt: "2026-12-01T00:00:00Z" }], page: pageInfo };
    else if (path.endsWith("/offline/practice-packages/assessment-1")) body = { id: "assessment-1", courseId: "course-1", title: "HTTP essentials", description: "Check the basics", mode: "PRACTICE", questions: [{ id: "question-1", questionOrder: 1, questionType: "MULTIPLE_CHOICE", content: "What protocol serves web pages?", optionsJson: '["HTTP","SMTP"]', correctAnswer: "HTTP", explanation: "HTTP is used by the web.", points: 1 }] };
    else if (path.endsWith("/offline/sync")) { synced = true; body = { syncedCount: 1, results: [{ localAttemptId: (route.request().postDataJSON() as { items: Array<{ localAttemptId: string }> }).items[0].localAttemptId, status: "APPLIED" }] }; }
    else return route.fulfill({ status: 404, body: "{}" });
    return route.fulfill({ status: 200, contentType: "application/json", headers: { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" }, body: JSON.stringify(body) });
  });

  await page.goto("/learn/course-1/assessments");
  await page.getByRole("button", { name: "Save practice offline" }).click();
  await expect(page.getByText("Saved on this device", { exact: true })).toBeVisible();
  await context.setOffline(true);
  await page.getByRole("link", { name: "Practise offline" }).click();
  await expect(page.getByRole("heading", { name: "HTTP essentials" })).toBeVisible();
  await page.getByRole("button", { name: "Start practice" }).click();
  await page.getByRole("radio", { name: "HTTP" }).check();
  await page.getByRole("button", { name: "Finish and save practice" }).click();
  await expect(page.getByText("Score: 1 / 1 points")).toBeVisible();
  await context.setOffline(false);
  await expect.poll(() => synced).toBe(true);
});

test("account display settings apply after save", async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem("accessToken", "test-token"));
  await page.route("**/api/v1/**", async (route) => {
    const path = new URL(route.request().url()).pathname;
    const method = route.request().method();
    if (method === "OPTIONS") return route.fulfill({ status: 204, headers: { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" } });
    let body: unknown;
    if (path.endsWith("/auth/me")) body = profile;
    else if (path.endsWith("/me/preferences") && method === "GET") body = { fontScale: 100, theme: "LIGHT", highContrast: false, revision: 0, updatedAt: null };
    else if (path.endsWith("/me/preferences") && method === "PUT") body = { ...(route.request().postDataJSON() as object), revision: 1, updatedAt: "2026-12-12T00:00:00Z" };
    else return route.fulfill({ status: 404, body: "{}" });
    return route.fulfill({ status: 200, contentType: "application/json", headers: { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" }, body: JSON.stringify(body) });
  });

  await page.goto("/account");
  await expect(page.getByRole("heading", { name: "Display and accessibility" })).toBeVisible();
  await page.getByLabel("Theme").selectOption("DARK");
  await page.getByLabel("Higher contrast").check();
  await page.getByRole("button", { name: "Save settings" }).click();
  await expect(page.locator("html")).toHaveAttribute("data-theme", "DARK");
  await expect(page.locator("html")).toHaveAttribute("data-high-contrast", "true");
});

// --- Autosave and deadline -------------------------------------------------------------------

const cors = { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" };
const reply = (route: Route, body: unknown, status = 200) => route.fulfill({ status, contentType: "application/json", headers: cors, body: JSON.stringify(body) });
type SaveBody = { revision: number; answers: Array<{ questionId: string; answerText: string }> };
const textOf = (body: SaveBody, questionId: string) => body.answers.find((a) => a.questionId === questionId)?.answerText;

const attemptDetail = (deadlineAt: string | null, draftRevision: number, saved: Record<string, string> = {}) => ({
  attemptId: "attempt-1", assessmentId: "assessment-1", assessmentTitle: "HTTP essentials", courseId: "course-1", status: "IN_PROGRESS", startedAt: "2026-12-01T00:00:00Z", deadlineAt, submittedAt: null, draftRevision,
  questions: ["essay-1", "essay-2"].map((id, index) => ({ id, questionOrder: index + 1, questionType: "ESSAY", content: `Essay ${index + 1}`, optionsJson: null, points: 5, savedAnswer: saved[id] ?? null })),
});
const result = { attemptId: "attempt-1", assessmentId: "assessment-1", assessmentTitle: "HTTP essentials", courseId: "course-1", status: "SUBMITTED", totalScore: 0, maxPoints: 10, submittedAt: "2026-12-01T00:01:00Z", details: [] };

const mockAttempt = async (page: Page, handle: (route: Route, path: string, method: string) => Promise<void>) => {
  await page.addInitScript(() => sessionStorage.setItem("accessToken", "test-token"));
  await page.route("**/api/v1/**", async (route) => {
    const path = new URL(route.request().url()).pathname;
    const method = route.request().method();
    if (method === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    if (path.endsWith("/auth/me")) return reply(route, profile);
    if (path.endsWith("/attempts/attempt-1/result")) return reply(route, result);
    return handle(route, path, method);
  });
};

test("answers are restored, autosaved and merged after a revision conflict", async ({ page }) => {
  const saves: SaveBody[] = [];
  let server = { revision: 3, answers: { "essay-1": "Saved on another device" } as Record<string, string> };
  let offline = false;
  await mockAttempt(page, async (route, path, method) => {
    if (offline) return route.abort("internetdisconnected");
    if (path.endsWith("/attempts/attempt-1") && method === "GET") return reply(route, attemptDetail(null, server.revision, server.answers));
    if (path.endsWith("/attempts/attempt-1/answers") && method === "PUT") {
      const body = route.request().postDataJSON() as SaveBody;
      saves.push(body);
      if (body.revision !== server.revision) return reply(route, { code: "DRAFT_REVISION_CONFLICT", detail: "stale" }, 409);
      server = { revision: body.revision + 1, answers: Object.fromEntries(body.answers.map((a) => [a.questionId, a.answerText])) };
      return reply(route, { revision: server.revision, savedAt: new Date().toISOString() });
    }
    return reply(route, {}, 404);
  });

  await page.goto("/attempts/attempt-1");
  const first = page.getByRole("textbox", { name: "Answer to question 1" });
  const second = page.getByRole("textbox", { name: "Answer to question 2" });
  await expect(first).toHaveValue("Saved on another device");

  // Another tab saves question 1 while this one types question 2.
  server = { revision: 4, answers: { "essay-1": "Newer text from the other tab" } };
  await second.fill("Typed here");
  await expect(first).toHaveValue("Newer text from the other tab");
  await expect(second).toHaveValue("Typed here");
  await expect(page.getByText("Saved", { exact: true })).toBeVisible();
  const last = saves[saves.length - 1];
  expect(last.revision).toBe(4);
  expect(textOf(last, "essay-1")).toBe("Newer text from the other tab");
  expect(textOf(last, "essay-2")).toBe("Typed here");

  offline = true;
  await second.fill("Typed while offline");
  await expect(page.getByText("Offline, not saved yet")).toBeVisible();
  offline = false;
  await expect(page.getByText("Saved", { exact: true })).toBeVisible({ timeout: 10_000 });
  expect(server.answers["essay-2"]).toBe("Typed while offline");
});

test("answers are submitted automatically when the time runs out, retrying while offline", async ({ page }) => {
  const deadlineAt = new Date(Date.now() + 4_000).toISOString();
  let submits = 0;
  let submitted: SaveBody | undefined;
  await mockAttempt(page, async (route, path, method) => {
    if (path.endsWith("/attempts/attempt-1") && method === "GET") return reply(route, attemptDetail(deadlineAt, 0));
    if (path.endsWith("/attempts/attempt-1/answers")) return reply(route, { revision: (route.request().postDataJSON() as SaveBody).revision + 1, savedAt: new Date().toISOString() });
    if (path.endsWith("/attempts/attempt-1/submit")) {
      if (++submits === 1) return route.abort("internetdisconnected");
      submitted = route.request().postDataJSON() as SaveBody;
      return reply(route, result);
    }
    return reply(route, {}, 404);
  });

  await page.goto("/attempts/attempt-1");
  await page.getByRole("textbox", { name: "Answer to question 1" }).fill("My last answer");
  await expect(page.getByText("Time is up.")).toBeVisible({ timeout: 10_000 });
  await expect(page.getByRole("textbox", { name: "Answer to question 1" })).toBeEnabled();
  await expect(page.getByRole("button", { name: "Submit assessment" })).toBeEnabled();
  await expect(page).toHaveURL(/\/attempts\/attempt-1\/result$/, { timeout: 15_000 });
  expect(textOf(submitted!, "essay-1")).toBe("My last answer");
});

test("a fast device clock does not submit early, and the form locks only when the server refuses", async ({ page }) => {
  // For this device the deadline has passed; the server time in the save response says one minute is left.
  const deadline = Date.now() - 10_000;
  let expired = false;
  let submits = 0;
  await mockAttempt(page, async (route, path, method) => {
    if (path.endsWith("/attempts/attempt-1") && method === "GET") return reply(route, attemptDetail(new Date(deadline).toISOString(), 0));
    if (path.endsWith("/attempts/attempt-1/answers")) {
      if (expired) return reply(route, { code: "ATTEMPT_EXPIRED", detail: "late" }, 409);
      return reply(route, { revision: (route.request().postDataJSON() as SaveBody).revision + 1, savedAt: new Date(deadline - 60_000).toISOString() });
    }
    if (path.endsWith("/attempts/attempt-1/submit")) { submits++; return reply(route, result); }
    return reply(route, {}, 404);
  });

  await page.goto("/attempts/attempt-1");
  await expect(page.getByRole("timer")).toHaveText(/Time left: (1:00|0:5\d)/);
  await expect(page.getByRole("textbox", { name: "Answer to question 1" })).toBeEnabled();
  expect(submits).toBe(0);

  expired = true;
  await page.getByRole("textbox", { name: "Answer to question 1" }).fill("Too late");
  await expect(page.getByText("the server no longer accepts answers")).toBeVisible();
  await expect(page.getByRole("textbox", { name: "Answer to question 1" })).toBeDisabled();
  await expect(page.getByRole("button", { name: "Submit assessment" })).toBeDisabled();
  expect(submits).toBe(0);
});

test("assessment list offers only what the used attempts still allow", async ({ page }) => {
  await page.addInitScript(() => sessionStorage.setItem("accessToken", "test-token"));
  const assessment = (id: string, title: string, maxAttempts: number | null) => ({ id, courseId: "course-1", lessonId: null, title, description: null, mode: "GRADED", status: "PUBLISHED", timeLimitMinutes: null, maxAttempts, totalPoints: 10, createdAt: "2026-12-01T00:00:00Z" });
  const attempt = (assessmentId: string, status: string, score: number | null, maxAttempts: number | null) => ({ attemptId: `attempt-${assessmentId}`, assessmentId, assessmentTitle: assessmentId, courseId: "course-1", courseTitle: "Web basics", type: "GRADED", status, offlineSync: false, score, maxPoints: 10, startedAt: "2026-12-01T00:00:00Z", submittedAt: status === "IN_PROGRESS" ? null : "2026-12-01T00:05:00Z", maxAttempts, deadlineAt: null });
  await page.route("**/api/v1/**", async (route) => {
    const path = new URL(route.request().url()).pathname;
    const cors = { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" };
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    let body: unknown;
    if (path.endsWith("/auth/me")) body = profile;
    else if (path.endsWith("/courses/course-1/assessments")) body = { content: [assessment("used", "Used up", 1), assessment("open", "Half done", 2), assessment("fresh", "Never tried", 2)], page: { ...pageInfo, totalElements: 3 } };
    else if (path.endsWith("/me/attempts")) body = { content: [attempt("used", "GRADED", 7, 1), attempt("open", "IN_PROGRESS", null, 2)], page: { ...pageInfo, totalElements: 2 } };
    else return route.fulfill({ status: 404, headers: cors, body: "{}" });
    return route.fulfill({ status: 200, contentType: "application/json", headers: cors, body: JSON.stringify(body) });
  });

  await page.goto("/learn/course-1/assessments");
  const card = (title: string) => page.getByRole("article").filter({ has: page.getByRole("heading", { name: title }) });
  await expect(card("Used up").getByText("No attempts left")).toBeVisible();
  await expect(card("Used up").getByText("Latest: 7 / 10 points")).toBeVisible();
  await expect(card("Used up").getByRole("link", { name: "View result of Used up" })).toBeVisible();
  await expect(card("Used up").getByRole("button")).toHaveCount(0);
  await expect(card("Half done").getByRole("button", { name: "Resume: Half done" })).toBeVisible();
  await expect(card("Never tried").getByRole("button", { name: "Start: Never tried" })).toBeVisible();
  await expect(card("Never tried").getByText("0 of 2 attempts used")).toBeVisible();
});

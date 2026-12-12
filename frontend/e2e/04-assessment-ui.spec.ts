import { expect, test } from "@playwright/test";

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
    else if (path.endsWith("/courses/course-1/assessments")) body = { content: [{ id: "assessment-1", courseId: "course-1", lessonId: null, title: "HTTP essentials", description: "Check the basics", mode: "PRACTICE", status: "PUBLISHED", timeLimitMinutes: null, maxAttempts: null, totalPoints: 1, gradesPublished: true, createdAt: "2026-12-01T00:00:00Z" }], page: pageInfo };
    else if (path.endsWith("/assessments/assessment-1/attempts")) body = { attemptId: "attempt-1", assessmentId: "assessment-1", status: "IN_PROGRESS" };
    else if (path.endsWith("/attempts/attempt-1") && method === "GET") body = { attemptId: "attempt-1", assessmentId: "assessment-1", status: "IN_PROGRESS", startedAt: "2026-12-01T00:00:00Z", deadlineAt: null, submittedAt: null, questions: [{ id: "question-1", questionOrder: 1, questionType: "MULTIPLE_CHOICE", content: "What protocol serves web pages?", optionsJson: '["HTTP","SMTP"]', points: 1, savedAnswer: null }] };
    else if (path.endsWith("/attempts/attempt-1/submit")) body = { attemptId: "attempt-1", status: "GRADED" };
    else if (path.endsWith("/attempts/attempt-1/result")) body = { attemptId: "attempt-1", assessmentId: "assessment-1", status: "GRADED", gradesPublished: true, totalScore: 1, maxPoints: 1, submittedAt: "2026-12-01T00:01:00Z", details: [{ questionId: "question-1", questionOrder: 1, questionType: "MULTIPLE_CHOICE", content: "What protocol serves web pages?", studentAnswer: "HTTP", correctAnswer: "HTTP", explanation: "HTTP is used by the web.", earnedPoints: 1, maxPoints: 1, instructorFeedback: null }] };
    else return route.fulfill({ status: 404, body: "{}" });
    return route.fulfill({ status: 200, contentType: "application/json", headers: { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" }, body: JSON.stringify(body) });
  });

  await page.goto("/learn/course-1/assessments");
  await expect(page.getByRole("heading", { name: "HTTP essentials" })).toBeVisible();
  await page.getByRole("button", { name: /start or resume/i }).click();
  await expect(page.getByText("What protocol serves web pages?")).toBeVisible();
  await page.getByRole("radio", { name: "HTTP" }).check();
  await page.getByRole("button", { name: "Submit assessment" }).click();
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
    else if (path.endsWith("/courses/course-1/assessments")) body = { content: [{ id: "assessment-1", courseId: "course-1", lessonId: null, title: "HTTP essentials", description: "Check the basics", mode: "PRACTICE", status: "PUBLISHED", timeLimitMinutes: null, maxAttempts: null, totalPoints: 1, gradesPublished: true, createdAt: "2026-12-01T00:00:00Z" }], page: pageInfo };
    else if (path.endsWith("/offline/practice-packages/assessment-1")) body = { id: "assessment-1", courseId: "course-1", title: "HTTP essentials", description: "Check the basics", mode: "PRACTICE", questions: [{ id: "question-1", questionOrder: 1, questionType: "MULTIPLE_CHOICE", content: "What protocol serves web pages?", optionsJson: '["HTTP","SMTP"]', correctAnswer: "HTTP", explanation: "HTTP is used by the web.", points: 1 }] };
    else if (path.endsWith("/offline/sync")) { synced = true; body = { syncedCount: 1, results: [{ localAttemptId: (route.request().postDataJSON() as { items: Array<{ localAttemptId: string }> }).items[0].localAttemptId, status: "APPLIED" }] }; }
    else return route.fulfill({ status: 404, body: "{}" });
    return route.fulfill({ status: 200, contentType: "application/json", headers: { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" }, body: JSON.stringify(body) });
  });

  await page.goto("/learn/course-1/assessments");
  await page.getByRole("button", { name: "Save practice offline" }).click();
  await expect(page.getByText("Saved on this device")).toBeVisible();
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

import { expect, test, type BrowserContext, type Page } from "@playwright/test";

// Mocked API (no backend needed). Run: npx playwright test --config playwright.ui.config.ts 07-community
const ME = "00000000-0000-0000-0000-000000000001";
const OTHER = "00000000-0000-0000-0000-000000000002";
const AT = "2026-12-20T08:00:00Z";
const profile = { id: ME, username: "learner", email: "learner@example.org", displayName: "A learner", platformRole: "USER", status: "ACTIVE", createdAt: AT };

const comment = (id: string, authorId: string, content: string, parentId: string | null = null) =>
  ({ id, lessonId: "lesson-1", parentId, authorId, content, edited: false, createdAt: AT, updatedAt: AT, replies: [] as unknown[] });

interface Api { failPost: boolean; hidden: boolean; posted: unknown[]; reports: unknown[]; unread: number; readAll: number }

const mockApi = async (context: BrowserContext): Promise<Api> => {
  const api: Api = { failPost: false, hidden: false, posted: [], reports: [], unread: 2, readAll: 0 };
  const threads = [comment("c1", OTHER, "Is HTTP stateless?")];
  const notifications = [
    { id: "n1", type: "COMMENT_REPLY", title: "New reply to your comment", message: "Yes, it is.", link: "/courses/course-1/lessons/lesson-1/discussion", referenceId: "c9", createdAt: AT, readAt: null as string | null },
    { id: "n2", type: "DEADLINE_REMINDER", title: "Deadline approaching: Essay", message: "Due at 2026-12-25T10:00:00Z", link: "/courses/course-1/deadlines", referenceId: "r1", createdAt: AT, readAt: null as string | null },
  ];
  const cors = { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" };
  await context.route("**/api/v1/**", async (route) => {
    const method = route.request().method();
    if (method === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    const path = new URL(route.request().url()).pathname;
    const reply = (status: number, body: unknown) => route.fulfill({ status, contentType: "application/json", headers: cors, body: JSON.stringify(body) });
    const paged = (content: unknown[]) => reply(200, { content, page: { size: 20, number: 0, totalElements: content.length, totalPages: 1 } });
    if (path.endsWith("/auth/me")) return reply(200, profile);
    if (path.endsWith("/auth/logout")) return reply(200, {});
    if (path.endsWith("/lessons/lesson-1/discussion")) {
      if (method === "GET") return paged(threads);
      if (api.hidden) return reply(403, { code: "COURSE_HIDDEN", detail: "This course is hidden" });
      if (api.failPost) return reply(500, {});
      const body = route.request().postDataJSON() as { content: string; parentCommentId?: string };
      api.posted.push(body);
      const created = comment(`new-${api.posted.length}`, ME, body.content, body.parentCommentId ?? null);
      if (body.parentCommentId) threads[0].replies.push(created);
      else threads.push(created);
      return reply(201, created);
    }
    if (path.endsWith("/comments/c1/reports")) {
      api.reports.push(route.request().postDataJSON());
      return reply(201, { id: "report-1", commentId: "c1", status: "OPEN" });
    }
    // Not the course team: no moderation controls.
    if (path.endsWith("/courses/course-1/learners")) return reply(403, { code: "NOT_COURSE_TEAM" });
    if (path.endsWith("/notifications/unread-count")) return reply(200, { count: api.unread });
    if (path.endsWith("/notifications/n1/read")) {
      notifications[0].readAt = AT;
      api.unread -= 1;
      return reply(200, notifications[0]);
    }
    if (path.endsWith("/notifications/read-all")) {
      api.readAll += 1;
      for (const item of notifications) item.readAt = AT;
      const count = api.unread;
      api.unread = 0;
      return reply(200, { count });
    }
    if (path.endsWith("/notifications")) return paged(notifications);
    if (path.endsWith("/learning/my-courses")) return paged([{ enrolmentId: "e1", courseId: "course-1", courseTitle: "Web basics" }]);
    return reply(404, {});
  });
  return api;
};

const signedInPage = async (context: BrowserContext): Promise<Page> => {
  const page = await context.newPage();
  await page.addInitScript(() => {
    // Only for the first load: a later logout must stay logged out.
    if (sessionStorage.getItem("seeded")) return;
    sessionStorage.setItem("seeded", "1");
    sessionStorage.setItem("accessToken", "test-token");
    sessionStorage.setItem("refreshToken", "test-refresh");
  });
  return page;
};

const DISCUSSION = "/courses/course-1/lessons/lesson-1/discussion";

test("a learner posts and replies, and a failed post keeps the text", async ({ context }) => {
  const api = await mockApi(context);
  const page = await signedInPage(context);
  await page.goto(DISCUSSION);
  await expect(page.getByText("Is HTTP stateless?")).toBeVisible();
  await expect(page.getByRole("button", { name: /^Delete/ })).toHaveCount(0);

  const box = page.getByLabel("Add to the discussion");
  api.failPost = true;
  await box.fill("What about cookies?");
  await page.getByRole("button", { name: "Post comment" }).click();
  await expect(page.getByRole("alert").filter({ hasText: "Your text is still here." })).toBeVisible();
  await page.reload();
  await expect(box).toHaveValue("What about cookies?");

  api.failPost = false;
  await page.getByRole("button", { name: "Post comment" }).click();
  await expect(page.getByRole("article", { name: /^You,/ })).toContainText("What about cookies?");
  await expect(box).toHaveValue("");

  await page.getByRole("button", { name: /^Reply to comment/ }).click();
  await page.getByLabel("Your reply").fill("It is.");
  await page.getByRole("button", { name: "Post reply" }).click();
  await expect(page.getByRole("list", { name: "Replies" })).toContainText("It is.");
  expect(api.posted).toEqual([{ content: "What about cookies?" }, { content: "It is.", parentCommentId: "c1" }]);
  // Account ids never reach the screen.
  await expect(page.locator("main")).not.toContainText(OTHER);

  api.hidden = true;
  await box.fill("One more");
  await page.getByRole("button", { name: "Post comment" }).click();
  await expect(page.getByRole("alert").filter({ hasText: "This course is hidden" })).toBeVisible();
});

test("reporting a comment needs a reason and confirms it was sent", async ({ context }) => {
  const api = await mockApi(context);
  const page = await signedInPage(context);
  await page.goto(DISCUSSION);
  await page.getByRole("button", { name: /^Report comment/ }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "Send report" }).click();
  await expect(dialog.getByRole("alert")).toContainText("Say why you are reporting this comment.");
  await dialog.getByLabel("Reason (required)").fill("Spam");
  await dialog.getByRole("button", { name: "Send report" }).click();
  await expect(page.getByText("Report sent to the administrators.")).toBeVisible();
  expect(api.reports).toEqual([{ reason: "Spam" }]);
});

test("the bell shows the unread count and follows mark read", async ({ context }) => {
  const api = await mockApi(context);
  const page = await signedInPage(context);
  await page.goto("/notifications");
  await expect(page.getByRole("link", { name: "Notifications, 2 unread" })).toBeVisible();
  await expect(page.getByText(/Web basics ·/).first()).toBeVisible();
  await expect(page.locator("main")).not.toContainText("2026-12-25T10:00:00Z");
  await expect(page.getByRole("link", { name: "View discussion" })).toHaveAttribute("href", DISCUSSION);

  await page.getByRole("button", { name: "Mark as read: New reply to your comment" }).click();
  await expect(page.getByRole("link", { name: "Notifications, 1 unread" })).toBeVisible();

  await page.getByRole("button", { name: "Mark all as read" }).click();
  await expect(page.getByRole("link", { name: "Notifications", exact: true })).toBeVisible();
  await expect(page.getByRole("button", { name: /^Mark as read/ })).toHaveCount(0);
  expect(api.readAll).toBe(1);
});

test("the owner is told why a reminder or announcement was refused and keeps the text", async ({ context }) => {
  await mockApi(context);
  const course = { id: "course-1", title: "Web basics", status: "PUBLISHED", level: "BEGINNER", version: 1, categoryId: "cat-1" };
  const cors = { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" };
  // Registered last, so it answers these paths before the general mock.
  await context.route("**/api/v1/**/courses/course-1**", async (route) => {
    const method = route.request().method();
    if (method === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    const reply = (status: number, body: unknown) => route.fulfill({ status, contentType: "application/json", headers: cors, body: JSON.stringify(body) });
    const path = new URL(route.request().url()).pathname;
    if (path.endsWith("/instructor/courses/course-1")) return reply(200, course);
    if (method === "GET") return reply(200, { content: [], page: { size: 10, number: 0, totalElements: 0, totalPages: 0 } });
    if (path.endsWith("/announcements")) return reply(409, { code: "COURSE_HIDDEN" });
    return reply(400, { code: "DEADLINE_TOO_SOON", errors: { dueAt: "must be more than 3600 seconds from now" } });
  });
  const page = await signedInPage(context);

  await page.goto("/instructor/courses/course-1?tab=reminders");
  await page.getByLabel("What is due").fill("Essay");
  await page.getByLabel("Due date and time").fill("2030-01-01T10:00");
  await page.getByRole("button", { name: "Add reminder" }).click();
  await expect(page.getByRole("alert").filter({ hasText: "more than 1h 00m from now" })).toBeVisible();
  await expect(page.getByLabel("What is due")).toHaveValue("Essay");

  await page.getByRole("tab", { name: "Announcements" }).click();
  await page.getByLabel("Title").fill("Week 2");
  await page.getByLabel("Message").fill("Read module 2.");
  await page.getByRole("button", { name: "Post announcement" }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByRole("button", { name: "Post to learners" }).click();
  await expect(dialog.getByRole("alert")).toContainText("This course is hidden");
  await dialog.getByRole("button", { name: "Cancel" }).click();
  await expect(page.getByLabel("Message")).toHaveValue("Read module 2.");
});

import { expect, test, type BrowserContext, type Page } from "@playwright/test";

// Mocked API (no backend needed). Run: npx playwright test e2e/06-offline-session.spec.ts
const profile = { id: "00000000-0000-0000-0000-000000000001", username: "learner", email: "learner@example.org", displayName: "A learner", platformRole: "USER", status: "ACTIVE", createdAt: "2026-12-01T00:00:00Z" };
const progress = { courseId: "course-1", percent: 0, completedLessons: 0, totalLessons: 2, status: "ACTIVE" };
const titles: Record<string, string> = { "lesson-1": "What is HTTP", "lesson-2": "Status codes" };
const outline = {
  courseId: "course-1", courseTitle: "Web basics", progress,
  chapters: [{ chapterId: "chapter-1", title: "Start", position: 1, completedLessons: 0, totalLessons: 2,
    lessons: Object.entries(titles).map(([lessonId, title], index) => ({ lessonId, title, type: "TEXT", position: index + 1, durationSeconds: null, state: "NOT_STARTED" })) }],
};
const lesson = (lessonId: string) => ({ courseId: "course-1", lessonId, title: titles[lessonId], type: "TEXT", durationSeconds: null, state: "NOT_STARTED", positionSeconds: null, positionPercent: null, previousLessonId: lessonId === "lesson-2" ? "lesson-1" : null, nextLessonId: lessonId === "lesson-1" ? "lesson-2" : null, content: `Notes about ${titles[lessonId]}.` });

type SyncOp = { operationId: string; type: string; lessonId: string };
interface Api { offline: boolean; refuseSession: boolean; holdPositionMs: number; sync?: (ops: SyncOp[]) => unknown[] }

const mockApi = async (context: BrowserContext): Promise<Api> => {
  const api: Api = { offline: false, refuseSession: false, holdPositionMs: 0 };
  const cors = { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" };
  await context.route("**/api/v1/**", async (route) => {
    // Routed requests are answered even when the context is offline, so the mock fails them itself.
    const path = new URL(route.request().url()).pathname;
    // A connection that fails slowly: the save is still on its way when the next click happens.
    if (api.offline && path.endsWith("/position")) await new Promise((resolve) => setTimeout(resolve, api.holdPositionMs));
    if (api.offline) return route.abort("internetdisconnected");
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    const reply = (status: number, body: unknown) => route.fulfill({ status, contentType: "application/json", headers: cors, body: JSON.stringify(body) });
    if (path.endsWith("/auth/me")) return reply(200, profile);
    if (path.endsWith("/auth/refresh")) return reply(401, { code: "TOKEN_REVOKED" });
    if (api.refuseSession) return reply(401, { code: "TOKEN_REVOKED" });
    if (path.endsWith("/auth/logout")) return reply(200, {});
    if (path.endsWith("/courses/course-1/outline")) return reply(200, outline);
    if (path.endsWith("/courses/course-1/resume")) return reply(200, { courseId: "course-1", lessonId: "lesson-1", positionSeconds: null, positionPercent: null, reason: "NOT_STARTED" });
    if (path.endsWith("/position")) return reply(200, { lessonId: "lesson-1", state: "IN_PROGRESS", positionSeconds: null, positionPercent: 100, completedAt: null, applied: true, courseProgress: progress });
    const opened = /\/lessons\/(lesson-\d)$/.exec(path);
    if (opened) return reply(200, lesson(opened[1]));
    if (path.endsWith("/learning/sync") && api.sync) return reply(200, { results: api.sync((route.request().postDataJSON() as { operations: SyncOp[] }).operations), progress: [] });
    return reply(404, {});
  });
  return api;
};

const signedInPage = async (context: BrowserContext): Promise<Page> => {
  const page = await context.newPage();
  await page.addInitScript(() => {
    sessionStorage.setItem("accessToken", "test-token");
    sessionStorage.setItem("refreshToken", "test-refresh");
  });
  return page;
};

/** A new tab has no tokens; reporting no connection is what reopening the installed app offline looks like. */
const reopenOffline = async (context: BrowserContext): Promise<Page> => {
  const page = await context.newPage();
  await page.addInitScript(() => Object.defineProperty(Navigator.prototype, "onLine", { get: () => false }));
  return page;
};

const downloadCourse = async (page: Page) => {
  await page.goto("/learn/course-1?lesson=lesson-1");
  await page.getByRole("button", { name: "Save reading lessons offline" }).click();
  await expect(page.getByText("2 reading lessons available offline")).toBeVisible();
};

const logOut = async (page: Page) => {
  await page.getByRole("button", { name: "A learner" }).click();
  await page.getByRole("button", { name: "Log out" }).click();
};

const storedCounts = (page: Page) => page.evaluate(() => new Promise<Record<string, number>>((resolve, reject) => {
  const open = indexedDB.open("learn-anywhere-offline-v1");
  open.onerror = () => reject(open.error);
  open.onsuccess = () => {
    const names = ["content", "pending", "practicePending"];
    const tx = open.result.transaction(names, "readonly");
    const counts: Record<string, number> = {};
    for (const name of names) tx.objectStore(name).count().onsuccess = (event) => { counts[name] = (event.target as IDBRequest<number>).result; };
    tx.oncomplete = () => { open.result.close(); resolve(counts); };
  };
}));

test("downloaded content stays readable after the app is reopened offline, until logout", async ({ context }) => {
  const api = await mockApi(context);
  const first = await signedInPage(context);
  await downloadCourse(first);
  await first.close();

  api.offline = true;
  const reopened = await reopenOffline(context);
  await reopened.goto("/learn");
  await expect(reopened.getByText("Showing the courses saved on this device")).toBeVisible();
  await reopened.getByRole("link", { name: "Web basics" }).click();
  await expect(reopened.getByText("Notes about What is HTTP.")).toBeVisible();
  const stored = await reopened.evaluate(() => JSON.stringify({ ...localStorage }));
  expect(stored).not.toContain("test-token");
  expect(stored).not.toContain("test-refresh");
  expect(stored).not.toContain("learner@example.org");

  // Reading offline queues the reading position, so logout warns first. The write happens after the failed
  // request, so wait for it: the text being visible does not mean the position is stored yet.
  await expect.poll(async () => (await storedCounts(reopened)).pending).toBe(1);
  await logOut(reopened);
  await reopened.getByRole("button", { name: "Log out and delete" }).click();
  await expect(reopened.getByRole("link", { name: "Log in" })).toBeVisible();
  expect(await storedCounts(reopened)).toEqual({ content: 0, pending: 0, practicePending: 0 });

  const afterLogout = await reopenOffline(context);
  await afterLogout.goto("/learn");
  await expect(afterLogout).toHaveURL(/\/auth\/login/);
});

test("logout waits for a position save that is still on its way, then warns about it", async ({ context }) => {
  const api = await mockApi(context);
  const first = await signedInPage(context);
  await downloadCourse(first);
  await first.close();

  api.offline = true;
  api.holdPositionMs = 1_500;
  const reopened = await reopenOffline(context);
  const save = reopened.waitForRequest((request) => request.method() !== "OPTIONS" && request.url().endsWith("/position"));
  await reopened.goto("/learn/course-1");
  await save;
  await logOut(reopened);
  const dialog = reopened.getByRole("dialog");
  await expect(dialog).toContainText("1 item saved on this device has not reached the server.");
  await dialog.getByRole("button", { name: "Log out and delete" }).click();
  await expect(reopened.getByRole("link", { name: "Log in" })).toBeVisible();
  expect(await storedCounts(reopened)).toEqual({ content: 0, pending: 0, practicePending: 0 });
});

test("logout asks before dropping unsynced work", async ({ context }) => {
  const api = await mockApi(context);
  const page = await signedInPage(context);
  await downloadCourse(page);
  await expect(page.getByText("Notes about What is HTTP.")).toBeVisible();

  api.offline = true;
  await context.setOffline(true);
  await page.getByRole("button", { name: "Mark complete" }).click();
  await expect(page.getByText("Completed · waiting to sync", { exact: true })).toBeVisible();
  await expect(page.getByText("1 of 2 lessons · 50% · 1 waiting to sync")).toBeVisible();

  await logOut(page);
  const dialog = page.getByRole("dialog");
  await expect(dialog).toContainText("1 item saved on this device has not reached the server.");
  await dialog.getByRole("button", { name: "Cancel" }).click();
  await expect(page.getByRole("button", { name: "A learner" })).toBeVisible();
  expect((await storedCounts(page)).pending).toBe(1);

  await logOut(page);
  await dialog.getByRole("button", { name: "Log out and delete" }).click();
  await expect(page.getByRole("link", { name: "Log in" })).toBeVisible();
  expect(await storedCounts(page)).toEqual({ content: 0, pending: 0, practicePending: 0 });
});

test("a repeated rejection is reported, and work for an unavailable course is kept", async ({ context }) => {
  const api = await mockApi(context);
  const page = await signedInPage(context);
  await downloadCourse(page);

  api.offline = true;
  await context.setOffline(true);
  await page.getByRole("button", { name: "Mark complete" }).click();
  await page.getByRole("button", { name: "Next lesson" }).click();
  await expect(page.getByText("Notes about Status codes.")).toBeVisible();
  await page.getByRole("button", { name: "Mark complete" }).click();
  await expect(page.getByText("2 waiting to sync")).toBeVisible();

  api.sync = (ops) => ops.map(({ operationId, type, lessonId }) => {
    if (type !== "COMPLETE_LESSON") return { operationId, status: "APPLIED", code: null };
    return lessonId === "lesson-1"
      ? { operationId, status: "DUPLICATE", previousStatus: "REJECTED", code: "LESSON_LOCKED" }
      : { operationId, status: "REJECTED", code: "COURSE_NOT_AVAILABLE" };
  });
  api.offline = false;
  await context.setOffline(false);

  await expect(page.getByRole("alert").filter({ hasText: "Some offline work" })).toContainText("Marking “What is HTTP” as complete was not saved: the lesson was still locked.");
  await expect(page.getByText("1 waiting to sync")).toBeVisible();
  await expect.poll(async () => (await storedCounts(page)).pending).toBe(1);
});

test("an expired session keeps assessment drafts and forgets the device identity", async ({ context }) => {
  const api = await mockApi(context);
  const page = await signedInPage(context);
  await page.goto("/account");
  await expect(page.getByRole("heading", { name: "Account" })).toBeVisible();
  await page.evaluate((id) => sessionStorage.setItem(`assessment-draft:${id}:attempt-1`, '{"question-1":"HTTP"}'), profile.id);

  // Let the requests of this page finish first, or one of them ends the session before the click.
  await page.waitForLoadState("networkidle");
  api.refuseSession = true;
  await page.getByRole("link", { name: "My learning" }).click();
  await expect(page).toHaveURL(/\/auth\/login/);
  expect(await page.evaluate((id) => sessionStorage.getItem(`assessment-draft:${id}:attempt-1`), profile.id)).toBe('{"question-1":"HTTP"}');
  expect(await page.evaluate(() => [sessionStorage.getItem("accessToken"), localStorage.getItem("deviceProfile")])).toEqual([null, null]);
});

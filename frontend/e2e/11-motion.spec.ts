import { expect, test, type Page } from "@playwright/test";

const cors = { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" };
const courses = Array.from({ length: 12 }, (_, i) => ({
  id: `course-${i}`, slug: `course-${i}`, title: `Course ${i}`, subTitle: null, thumbnailUrl: null,
  categorySlug: "web", categoryName: "Web", level: "BEGINNER", publishedAt: "2026-12-01T00:00:00Z",
}));

const openCatalogue = async (page: Page) => {
  await page.route("**/api/v1/**", async (route) => {
    const path = new URL(route.request().url()).pathname;
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    const body = path.endsWith("/courses")
      ? { content: courses, page: { size: 12, number: 0, totalElements: 12, totalPages: 1 } }
      : path.endsWith("/categories") ? [] : {};
    const known = path.endsWith("/courses") || path.endsWith("/categories");
    return route.fulfill({ status: known ? 200 : 401, contentType: "application/json", headers: cors, body: JSON.stringify(body) });
  });
  await page.goto("/courses");
  await expect(page.getByRole("link", { name: "Course 0" })).toBeVisible();
  return page.locator("li", { has: page.getByRole("link", { name: "Course 11" }) });
};

test("a card below the fold appears when it is scrolled into view", async ({ page }) => {
  const last = await openCatalogue(page);
  await expect(last).toHaveCSS("opacity", "0");
  await last.scrollIntoViewIfNeeded();
  await expect(last).toHaveCSS("opacity", "1");
});

test("with reduced motion every card is visible at once and nothing animates", async ({ page }) => {
  await page.emulateMedia({ reducedMotion: "reduce" });
  const last = await openCatalogue(page);
  await expect(last).toHaveCSS("opacity", "1");
  await expect(last).toHaveCSS("animation-name", "none");
});

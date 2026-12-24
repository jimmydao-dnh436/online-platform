import { expect, test } from "@playwright/test";

const cors = { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" };
const course = {
  id: "course-1", slug: "web-basics", title: "Web basics", subTitle: null, thumbnailUrl: null, description: null, requirements: null,
  categorySlug: "web", categoryName: "Web", level: "BEGINNER", status: "PUBLISHED", instructorId: "owner-1",
  instructorName: "Taylor Nguyen", publishedAt: "2026-12-01T00:00:00Z", updatedAt: "2026-12-01T00:00:00Z", sections: [],
};

test("the public course page names the instructor and sends a visitor to log in", async ({ page }) => {
  await page.route("**/api/v1/**", async (route) => {
    const path = new URL(route.request().url()).pathname;
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    const found = path.endsWith("/courses/web-basics");
    return route.fulfill({ status: found ? 200 : 404, contentType: "application/json", headers: cors, body: JSON.stringify(found ? course : {}) });
  });

  await page.goto("/courses/web-basics");
  await expect(page.getByRole("heading", { level: 1, name: "Web basics" })).toBeVisible();
  await expect(page.getByText("Taught by Taylor Nguyen")).toBeVisible();
  await page.getByRole("link", { name: "Log in to enrol" }).click();
  await expect(page.getByRole("button", { name: /^Learner/ })).toBeVisible();
});

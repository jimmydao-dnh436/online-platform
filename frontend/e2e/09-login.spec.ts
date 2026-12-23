import { expect, test, type Page } from "@playwright/test";

const cors = { "access-control-allow-origin": "*", "access-control-allow-headers": "*", "access-control-allow-methods": "*" };
const profile = (platformRole: "USER" | "ADMIN") => ({ id: "00000000-0000-0000-0000-000000000001", username: "someone", email: "someone@example.org", displayName: "Someone", platformRole, status: "ACTIVE", createdAt: "2026-12-01T00:00:00Z" });

/** Mocks a successful password check for an account with the given role; returns the calls made to log out. */
const mockAccount = async (page: Page, role: "USER" | "ADMIN") => {
  const calls = { logout: 0 };
  await page.route("**/api/v1/**", async (route) => {
    const path = new URL(route.request().url()).pathname;
    if (route.request().method() === "OPTIONS") return route.fulfill({ status: 204, headers: cors });
    const json = (status: number, body: unknown) => route.fulfill({ status, contentType: "application/json", headers: cors, body: JSON.stringify(body) });
    if (path.endsWith("/auth/login")) return json(200, { accessToken: "access", refreshToken: "refresh", tokenType: "Bearer", expiresIn: 900 });
    if (path.endsWith("/auth/me")) return json(200, profile(role));
    if (path.endsWith("/auth/logout")) { calls.logout++; return route.fulfill({ status: 204, headers: cors }); }
    return json(404, {});
  });
  return calls;
};

const logInAs = async (page: Page, choice: RegExp) => {
  await page.getByRole("button", { name: choice }).click();
  await expect(page.getByLabel("Username or email")).toBeFocused();
  await page.getByLabel("Username or email").fill("someone");
  await page.getByLabel("Password").fill("a-test-password");
  await page.getByRole("button", { name: "Log in" }).click();
};

test("the administrator way in refuses an ordinary account and signs it out", async ({ page }) => {
  const calls = await mockAccount(page, "USER");
  await page.goto("/auth/login");
  await expect(page.getByLabel("Password")).toHaveCount(0);
  await logInAs(page, /^Administrator/);
  await expect(page.locator("#login-error")).toHaveText("This account is not an administrator. Go back and choose Learner.");
  expect(calls.logout).toBe(1);
  expect(await page.evaluate(() => sessionStorage.getItem("accessToken"))).toBeNull();

  // Back to the two choices, without the old error.
  await page.getByRole("link", { name: "Choose another account type" }).click();
  await expect(page.getByRole("button", { name: /^Learner/ })).toBeVisible();
  await expect(page.locator("#login-error")).toHaveCount(0);
});

test("each way in opens its own start page", async ({ page }) => {
  await mockAccount(page, "ADMIN");
  await page.goto("/auth/login");
  await logInAs(page, /^Learner/);
  await expect(page).toHaveURL(/\/learn$/);

  await page.evaluate(() => sessionStorage.clear());
  await page.goto("/auth/login");
  await logInAs(page, /^Administrator/);
  await expect(page).toHaveURL(/\/admin$/);
});

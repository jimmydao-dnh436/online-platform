import { expect, test } from "@playwright/test";

test("installed shell opens after network loss", async ({ page, context }) => {
  await page.goto("/");
  await expect(page.getByRole("heading", { name: /learn at your pace/i })).toBeVisible();
  await page.evaluate(() => navigator.serviceWorker.ready);
  await page.waitForFunction(() => Boolean(navigator.serviceWorker.controller));
  await context.setOffline(true);
  await page.reload();
  await expect(page.getByRole("heading", { name: /learn at your pace/i })).toBeVisible();
  await expect(page.getByText(/you are offline/i)).toBeVisible();
});

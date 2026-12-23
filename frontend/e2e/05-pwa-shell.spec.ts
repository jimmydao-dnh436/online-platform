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

test("every build chunk is available offline after the first visit", async ({ page }) => {
  await page.goto("/");
  await page.evaluate(() => navigator.serviceWorker.ready);
  const missing = await page.evaluate(async () => {
    const manifest = (await (await fetch("/asset-manifest.json")).json()) as Record<string, { file: string }>;
    const files = Object.values(manifest).map((entry) => `/${entry.file}`);
    const cached = await Promise.all(files.map((file) => caches.match(file, { ignoreVary: true })));
    return files.filter((_, index) => !cached[index]);
  });
  expect(missing).toEqual([]);
});

import { defineConfig, devices } from "@playwright/test";

export default defineConfig({
  testDir: "./e2e",
  testMatch: ["04-assessment-ui.spec.ts", "06-offline-session.spec.ts", "07-community.spec.ts", "08-teaching.spec.ts", "09-login.spec.ts", "10-course-page.spec.ts", "11-motion.spec.ts"],
  reporter: "list",
  // The dev server compiles on demand, so a busy machine can exceed the defaults (30 s / 5 s).
  timeout: 60_000,
  expect: { timeout: 10_000 },
  use: { baseURL: "http://127.0.0.1:5174", ...devices["Desktop Chrome"] },
  webServer: {
    command: "npm run dev -- --host 127.0.0.1 --port 5174 --strictPort",
    url: "http://127.0.0.1:5174",
    reuseExistingServer: false,
    timeout: 60_000,
  },
});

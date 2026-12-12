import { defineConfig, devices } from "@playwright/test";

export default defineConfig({
  testDir: "./e2e",
  testMatch: "05-pwa-shell.spec.ts",
  reporter: "list",
  use: { baseURL: "http://127.0.0.1:5176", ...devices["Desktop Chrome"] },
  webServer: {
    command: "npm run preview -- --host 127.0.0.1 --port 5176 --strictPort",
    url: "http://127.0.0.1:5176",
    reuseExistingServer: false,
    timeout: 60_000,
  },
});

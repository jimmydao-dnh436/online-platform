import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './e2e',
  timeout: 120_000,

  // Chạy tuần tự từng test
  fullyParallel: false,
  workers: 1,
  retries: 0,

  // Xuất tiến độ ra terminal ('list') và tạo file báo cáo web trực quan ('html')
  reporter: [
    ['list'],
    ['html', { outputFolder: 'playwright-report', open: 'never' }],
  ],

  use: {
    baseURL: 'http://localhost:5173',
    trace: 'retain-on-failure',
    screenshot: 'only-on-failure',
    // Full-page evidence screenshots must not catch cards before their entrance animation.
    contextOptions: { reducedMotion: 'reduce' },
  },

  // Chạy kiểm thử dựa ns trên trình duyệt Chromium (Desktop Chrome)
  projects: [
    {
      name: 'chromium',
      use: { ...devices['Desktop Chrome'] },
    },
  ],

  // Tự động bật server Frontend (Vite) tại cổng 5173 nếu

  webServer: {
    command: 'npm run dev -- --port 5173 --strictPort',
    url: 'http://localhost:5173',
    reuseExistingServer: true, // recycle existing Server
    timeout: 60_000,
  },
});

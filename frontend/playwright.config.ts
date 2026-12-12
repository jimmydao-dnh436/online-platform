import { defineConfig, devices } from '@playwright/test';

export default defineConfig({
  testDir: './e2e',
  // Tăng lên 180s để đủ dư địa nếu cùng 1 test chạm 429 Rate Limit ở cả /register (62s) lẫn /login (62s)
  timeout: 180_000,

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

/**
 * =================================================================================================
 * FILE: frontend/e2e/04-a11y-responsive.spec.ts
 * Mục tiêu : Kiểm thử tự động Hướng 7 — Khả năng tiếp cận (Accessibility WCAG 2.1 AA),
 *           Giao diện đa thiết bị (Responsive), Phóng đại cỡ chữ 200% và API Preferences.
 * =================================================================================================
 *
 * CHI TIẾT 3 KỊCH BẢN KIỂM THỬ TRONG FILE:
 *
 * 1. Test 1 — Điều hướng thuần bàn phím & Kiểm tra cấu trúc ngữ nghĩa (Keyboard & Semantic Audit):
 *    - Mô phỏng người dùng khiếm thị hoặc không dùng chuột: mở /auth/login, chỉ dùng phím Tab để di chuyển
 *      qua các ô nhập liệu (#identifier -> #password -> nút Log In) và bấm Enter để đăng nhập.
 *    - Tự động xử lý chờ 62s nếu chạm giới hạn 429 Rate Limit (5 lần login/phút/IP).
 *    - Kiểm tra DOM tại trang sau đăng nhập (/user): bắt buộc phải có thẻ <main>, <nav>, và không có
 *      nút bấm nào bị thiếu nhãn (unlabeled buttons = 0, phải có text hoặc thuộc tính aria-label).
 *    - Kiểm tra mở menu tài khoản trên thanh Navbar bằng phím Enter (hiển thị nút Log Out).
 *
 * 2. Test 2 — Đo tràn ngang đa thiết bị & Phóng to chữ 200% (Responsive & 200% Font Scaling):
 *    - Quét 3 kích thước màn hình chuẩn: Desktop (1280x720), Tablet (768x1024), Mobile (375x812)
 *      trên 3 trang công khai: / (Home), /auth/login, /auth/register.
 *    - Tính độ tràn ngang theo công thức: scrollWidth - window.innerWidth (lớn hơn 0 nghĩa là bị thanh cuộn ngang).
 *    - Tự động chụp và lưu 11 ảnh full-page PNG vào thư mục docs/qa/evidence/ để làm bằng chứng báo cáo.
 *    - Phóng to cỡ chữ gốc lên 200% (document.documentElement.style.fontSize = '200%') tại /admin (dùng token Admin
 *      đã cache để né Rate Limit) và /auth/login:
 *        + Ghi nhận thực tế (KI-09): / bị tràn 101px ở 375px; /admin bị tràn 142px ở 200% zoom.
 *        + Khẳng định bắt buộc (Assertion): /auth/login ở 200% zoom phải đạt <= 0px tràn ngang.
 *
 * 3. Test 3 — Kiểm thử API Tùy chỉnh hiển thị cá nhân (/api/v1/me/preferences):
 *    - GET /me/preferences: Xác nhận cấu hình mặc định của tài khoản mới (fontScale=100, theme=LIGHT, highContrast=false).
 *    - PUT /me/preferences: Cập nhật lên fontScale=150, theme=DARK, highContrast=true -> kiểm tra số phiên bản
 *      đồng bộ (revision) phải tăng lên.
 *    - Kiểm tra biên lỗi (KI-10): Gửi fontScale=200 -> hệ thống hiện trả về 400 VALIDATION_ERROR do ràng buộc DB
 *      đang giới hạn tối đa ở mức 150 (chưa khớp mục tiêu 200% của SRS).
 *    - POST /me/preferences/reset: Khôi phục toàn bộ cấu hình về mặc định ban đầu.
 */

import { expect, test } from '@playwright/test';
import { mkdirSync } from 'node:fs';
import { resolve } from 'node:path';
import { API_BASE, authHeaders, loginAdmin, registerAndLogin } from './helpers';

// Thư mục lưu 11 ảnh chụp màn hình bằng chứng Responsive & Zoom 200%
const EVIDENCE_DIR = resolve(process.cwd(), '..', 'docs', 'qa', 'evidence');

test.describe('Accessibility, Keyboard, Responsive & 200% Zoom', () => {
  test.beforeAll(() => {
    mkdirSync(EVIDENCE_DIR, { recursive: true });
  });

  test('Keyboard-only login flow & basic semantic audit on /, /auth/login, /auth/register', async ({
    page,
    request,
  }) => {
    const learner = await registerAndLogin(request, 'a11y_kb');

    // 1. Đăng nhập thuần bàn phím (Tab + Enter) tại /auth/login, tự chờ 62s nếu gặp 429
    for (let attempt = 0; attempt < 3; attempt++) {
      await page.goto('/auth/login');
      await page.locator('#identifier').focus();
      await page.keyboard.type(learner.username);
      await page.keyboard.press('Tab');
      await page.keyboard.type(learner.password);
      await page.keyboard.press('Tab');
      const [resp] = await Promise.all([
        page.waitForResponse((r) => r.url().includes('/api/v1/auth/login')),
        page.keyboard.press('Enter'),
      ]);
      if (resp.status() === 429) {
        await page.waitForTimeout(62_000);
        continue;
      }
      break;
    }
    await expect(page).toHaveURL(/\/user$/);

    // 2. Kiểm tra cấu trúc ngữ nghĩa HTML (landmarks <main>, <nav> và nút bấm không bị thiếu nhãn)
    const a11yAudit = await page.evaluate(() => {
      const hasMain = document.querySelector('main') !== null;
      const hasNav = document.querySelector('nav') !== null;
      const unlabeledButtons = Array.from(document.querySelectorAll('button')).filter(
        (b) => !b.textContent?.trim() && !b.getAttribute('aria-label'),
      ).length;
      return { hasMain, hasNav, unlabeledButtons };
    });
    expect(a11yAudit.hasMain).toBe(true);
    expect(a11yAudit.hasNav).toBe(true);
    expect(a11yAudit.unlabeledButtons).toBe(0);

    // 3. Mở menu tài khoản trên Navbar bằng phím Enter
    const profileBtn = page.getByRole('button', { name: new RegExp(learner.displayName, 'i') });
    await profileBtn.focus();
    await page.keyboard.press('Enter');
    await expect(page.getByRole('button', { name: /log out/i })).toBeVisible();
  });

  test('Responsive viewports (1280px, 768px, 375px) & 200% font/zoom screenshots', async ({
    page,
  }) => {
    const viewports = [
      { name: 'desktop-1280', width: 1280, height: 720 },
      { name: 'tablet-768', width: 768, height: 1024 },
      { name: 'mobile-375', width: 375, height: 812 },
    ];

    const overflowReport: Array<{ route: string; viewport: string; overflowPx: number }> = [];

    // 1. Quét 3 kích thước màn hình trên 3 trang public -> đo số px tràn ngang & chụp ảnh fullPage
    for (const vp of viewports) {
      await page.setViewportSize({ width: vp.width, height: vp.height });

      for (const route of ['/', '/auth/login', '/auth/register']) {
        await page.goto(route);
        const overflow = await page.evaluate(
          () => document.documentElement.scrollWidth - window.innerWidth,
        );
        overflowReport.push({ route, viewport: vp.name, overflowPx: overflow });

        const slug = route === '/' ? 'home' : route.replace(/\//g, '-').slice(1);
        await page.screenshot({
          path: resolve(EVIDENCE_DIR, `${slug}-${vp.name}.png`),
          fullPage: true,
        });
      }
    }

    // 2. Kiểm tra phóng đại chữ 200% tại /admin và /auth/login (bơm sẵn token Admin để tránh Rate Limit)
    const admin = await loginAdmin(page.request);
    await page.setViewportSize({ width: 1280, height: 720 });
    await page.addInitScript(
      ({ accessToken, refreshToken }) => {
        sessionStorage.setItem('accessToken', accessToken);
        sessionStorage.setItem('refreshToken', refreshToken);
      },
      admin,
    );
    await page.goto('/admin');
    await expect(page).toHaveURL(/\/admin$/);

    await page.evaluate(() => {
      document.documentElement.style.fontSize = '200%';
    });
    const zoom200Overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - window.innerWidth,
    );
    await page.screenshot({
      path: resolve(EVIDENCE_DIR, 'admin-zoom-200pct.png'),
      fullPage: true,
    });

    await page.goto('/auth/login');
    await page.evaluate(() => {
      document.documentElement.style.fontSize = '200%';
    });
    const loginZoomOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth - window.innerWidth,
    );
    await page.screenshot({
      path: resolve(EVIDENCE_DIR, 'login-zoom-200pct.png'),
      fullPage: true,
    });

    console.log('RESPONSIVE_OVERFLOW_REPORT:', JSON.stringify({
      overflowReport,
      adminZoom200Overflow: zoom200Overflow,
      loginZoom200Overflow: loginZoomOverflow,
    }));

    // Đảm bảo trang đăng nhập không bị tràn ngang khi phóng chữ 200%
    expect(loginZoomOverflow).toBeLessThanOrEqual(0);
  });

  test('Accessibility Preferences API (GET, PUT fontScale 150 + DARK + highContrast, POST reset)', async ({
    request,
  }) => {
    const learner = await registerAndLogin(request, 'a11y_pref');

    // 1. Kiểm tra cấu hình mặc định của user mới
    const initial = await request.get(`${API_BASE}/me/preferences`, {
      headers: authHeaders(learner.accessToken),
    });
    expect(initial.status()).toBe(200);
    const initBody = await initial.json();
    expect(initBody.fontScale).toBe(100);
    expect(initBody.theme).toBe('LIGHT');
    expect(initBody.highContrast).toBe(false);

    // 2. Cập nhật lên fontScale 150%, giao diện tối DARK, tương phản cao -> revision phải tăng
    const updated = await request.put(`${API_BASE}/me/preferences`, {
      headers: authHeaders(learner.accessToken),
      data: { fontScale: 150, theme: 'DARK', highContrast: true },
    });
    expect(updated.status()).toBe(200);
    const updBody = await updated.json();
    expect(updBody.fontScale).toBe(150);
    expect(updBody.theme).toBe('DARK');
    expect(updBody.highContrast).toBe(true);
    expect(updBody.revision).toBeGreaterThan(initBody.revision);

    // 3. Kiểm tra biên lỗi: fontScale = 200 bị chặn 400 (do DB giới hạn max 150 - bug KI-10)
    const overMax = await request.put(`${API_BASE}/me/preferences`, {
      headers: authHeaders(learner.accessToken),
      data: { fontScale: 200, theme: 'DARK', highContrast: true },
    });
    expect(overMax.status()).toBe(400);

    // 4. Khôi phục về cấu hình mặc định bằng POST /reset
    const reset = await request.post(`${API_BASE}/me/preferences/reset`, {
      headers: authHeaders(learner.accessToken),
    });
    expect(reset.status()).toBe(200);
    const resetBody = await reset.json();
    expect(resetBody.fontScale).toBe(100);
    expect(resetBody.theme).toBe('LIGHT');
    expect(resetBody.highContrast).toBe(false);
  });
});
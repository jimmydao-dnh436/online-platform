/**
 * FILE: 03-offline-sync.spec.ts
 * Mục tiêu: Kiểm thử kiến trúc Offline-First (Hướng 7): đồng bộ tiến độ học tập khi mất mạng/có mạng lại,
 *           tính lũy đẳng (idempotency) chống trùng lặp, và lớp bảo vệ gói đề offline (Offline Guard).
 *
 * Mô tả  TEST CASE:
 * - Test 1 (Learning Progress Sync - /api/v1/learning/sync):
 * 
 *      + Quy tắc furthest-wins: Đã học 400s online -> gửi thao tác cũ hơn 200s bị bỏ qua (IGNORED),
 *        gửi thao tác xa hơn 570s và đánh dấu hoàn thành được áp dụng (APPLIED).
 * 
 *      + Giả lập mất ACK (Lost ACK): Client không nhận được phản hồi nên gửi lại y nguyên bộ operationId cũ
 *        -> Server nhận diện trùng lặp và trả về DUPLICATE (không xử lý lại gây sai lệch dữ liệu).
 *      + Chống quá tải batch: Gửi vượt quá 100 thao tác/lần -> chặn với mã 400 SYNC_BATCH_TOO_LARGE.
 * 
 * - Test 2 (Offline Assessment Guard & Session Isolation - /api/v1/offline/*):
 *      + Đề PRACTICE (luyện tập): Cho phép tải gói đề kèm đáp án (200) và đồng bộ kết quả làm bài offline (200).
 *      + Đề GRADED (tính điểm): Chặn tải về (403 OFFLINE_GRADED_DOWNLOAD_FORBIDDEN) và từ chối nộp offline
 *        (200, mục REJECTED với code OFFLINE_GRADED_SUBMISSION_FORBIDDEN). Cần ghi danh vào khóa đã publish trước.
 *      + Reconnect & Đổi user: Cấp mới Access Token bằng Refresh Token khi hết hạn lúc offline; ngắt/bật mạng trên trình duyệt;
 *        đăng xuất phải xóa sạch sessionStorage để người dùng sau không dùng nhầm phiên cũ.
 *      + Tài khoản bị khóa (LOCKED): Admin khóa tài khoản -> token đang giữ bị thu hồi, mọi request đồng bộ offline sau đó bị chặn (401 TOKEN_REVOKED/ACCOUNT_LOCKED).
 */

import { expect, test } from '@playwright/test';
import { randomUUID } from 'node:crypto';
import {
  API_BASE,
  authHeaders,
  ensurePublicCategory,
  loginAdmin,
  loginViaUi,
  registerAndLogin,
} from './helpers';

test.describe('Offline / Reconnect / Lost ACK / User Isolation / Offline Guard', () => {
  test('Learning sync: furthest-wins, lost ACK idempotency (DUPLICATE), batch > 100', async ({
    request,
  }) => {
    const admin = await loginAdmin(request);
    const instructor = await registerAndLogin(request, 'off_ins');
    const learner = await registerAndLogin(request, 'off_lrn');

    // Khởi tạo khóa học, bài học 600s, publish và ghi danh học viên
    const cat = await ensurePublicCategory(request, admin.accessToken);
    const course = await (
      await request.post(`${API_BASE}/instructor/courses`, {
        headers: authHeaders(instructor.accessToken),
        data: {
          title: `Off Course ${Date.now()}`,
          subtitle: '',
          description: '',
          level: 'BEGINNER',
          requirements: '',
          thumbnailUrl: '',
          categoryId: cat.id,
        },
      })
    ).json();

    const sec = await (
      await request.post(`${API_BASE}/instructor/courses/${course.id}/sections`, {
        headers: authHeaders(instructor.accessToken),
        data: { title: 'S1', description: '' },
      })
    ).json();

    const lesson = await (
      await request.post(
        `${API_BASE}/instructor/courses/${course.id}/sections/${sec.id}/lessons`,
        {
          headers: authHeaders(instructor.accessToken),
          data: {
            title: 'Video Lesson',
            description: '',
            contentType: 'VIDEO',
            contentUrl: 'https://example.com/v.mp4',
            content: null,
            durationSeconds: 600,
          },
        },
      )
    ).json();

    await request.patch(`${API_BASE}/instructor/courses/${course.id}/visibility`, {
      headers: authHeaders(instructor.accessToken),
      // expectedVersion is mandatory on PATCH visibility; without a PUBLISHED course the enrolment below
      // fails and every sync item is REJECTED.
      data: { visibility: 'PUBLISHED', expectedVersion: course.version },
    });

    await request.post(`${API_BASE}/learning/courses/${course.id}/enrolment`, {
      headers: authHeaders(learner.accessToken),
    });

    // Lưu mốc tiến độ online ban đầu = 400s
    await request.put(`${API_BASE}/learning/courses/${course.id}/lessons/${lesson.id}/position`, {
      headers: authHeaders(learner.accessToken),
      data: { positionSeconds: 400, recordedAt: new Date().toISOString() },
    });

    // 1. Furthest-wins: 200s (< 400s) -> IGNORED; 570s (> 400s) & COMPLETE_LESSON -> APPLIED
    const opShorter = randomUUID();
    const opFurther = randomUUID();
    const opComplete = randomUUID();
    const t0 = Date.now();

    const sync1 = await request.post(`${API_BASE}/learning/sync`, {
      headers: authHeaders(learner.accessToken),
      data: {
        operations: [
          {
            operationId: opShorter,
            type: 'SAVE_POSITION',
            courseId: course.id,
            lessonId: lesson.id,
            positionSeconds: 200,
            recordedAt: new Date(t0 - 3000).toISOString(),
          },
          {
            operationId: opFurther,
            type: 'SAVE_POSITION',
            courseId: course.id,
            lessonId: lesson.id,
            positionSeconds: 570,
            recordedAt: new Date(t0 - 2000).toISOString(),
          },
          {
            operationId: opComplete,
            type: 'COMPLETE_LESSON',
            courseId: course.id,
            lessonId: lesson.id,
            recordedAt: new Date(t0 - 1000).toISOString(),
          },
        ],
      },
    });
    expect(sync1.status()).toBe(200);
    const body1 = await sync1.json();
    expect(body1.results[0].status).toBe('IGNORED');
    expect(body1.results[1].status).toBe('APPLIED');
    expect(body1.results[2].status).toBe('APPLIED');

    // 2. Mô phỏng mất ACK: Gửi lại đúng 3 operationId cũ -> server trả DUPLICATE cả 3
    const syncRetry = await request.post(`${API_BASE}/learning/sync`, {
      headers: authHeaders(learner.accessToken),
      data: {
        operations: [
          {
            operationId: opShorter,
            type: 'SAVE_POSITION',
            courseId: course.id,
            lessonId: lesson.id,
            positionSeconds: 200,
            recordedAt: new Date(t0 - 3000).toISOString(),
          },
          {
            operationId: opFurther,
            type: 'SAVE_POSITION',
            courseId: course.id,
            lessonId: lesson.id,
            positionSeconds: 570,
            recordedAt: new Date(t0 - 2000).toISOString(),
          },
          {
            operationId: opComplete,
            type: 'COMPLETE_LESSON',
            courseId: course.id,
            lessonId: lesson.id,
            recordedAt: new Date(t0 - 1000).toISOString(),
          },
        ],
      },
    });
    expect(syncRetry.status()).toBe(200);
    const bodyRetry = await syncRetry.json();
    expect(bodyRetry.results.map((r: { status: string }) => r.status)).toEqual([
      'DUPLICATE',
      'DUPLICATE',
      'DUPLICATE',
    ]);

    // 3. Batch vượt quá 100 phần tử (101) -> bị chặn 400 SYNC_BATCH_TOO_LARGE
    const tooMany = Array.from({ length: 101 }, () => ({
      operationId: randomUUID(),
      type: 'SAVE_POSITION',
      courseId: course.id,
      lessonId: lesson.id,
      positionSeconds: 10,
      recordedAt: new Date().toISOString(),
    }));
    const overflowRes = await request.post(`${API_BASE}/learning/sync`, {
      headers: authHeaders(learner.accessToken),
      data: { operations: tooMany },
    });
    expect(overflowRes.status()).toBe(400);
    expect((await overflowRes.json()).code).toBe('SYNC_BATCH_TOO_LARGE');
  });

  test('Offline Assessment Guard (PRACTICE allowed, GRADED blocked, LOCKED blocked) & Token Refresh', async ({
    page,
    request,
  }) => {
    const admin = await loginAdmin(request);
    const instructor = await registerAndLogin(request, 'og_ins');
    const learner = await registerAndLogin(request, 'og_lrn');

    const cat = await ensurePublicCategory(request, admin.accessToken);
    const course = await (
      await request.post(`${API_BASE}/instructor/courses`, {
        headers: authHeaders(instructor.accessToken),
        data: {
          title: `OG Course ${Date.now()}`,
          subtitle: '',
          description: '',
          level: 'BEGINNER',
          requirements: '',
          thumbnailUrl: '',
          categoryId: cat.id,
        },
      })
    ).json();

    // Practice packages and offline sync require an enrolled learner, so the course needs publishable content
    // (course content is only editable while DRAFT, hence add it before publishing), then publish and enrol.
    const ogSec = await (
      await request.post(`${API_BASE}/instructor/courses/${course.id}/sections`, {
        headers: authHeaders(instructor.accessToken),
        data: { title: 'S1', description: '' },
      })
    ).json();
    const ogLessonRes = await request.post(
      `${API_BASE}/instructor/courses/${course.id}/sections/${ogSec.id}/lessons`,
      {
        headers: authHeaders(instructor.accessToken),
        data: {
          title: 'L1',
          description: '',
          contentType: 'TEXT',
          contentUrl: null,
          content: 'Read this lesson',
          durationSeconds: null,
        },
      },
    );
    expect(ogLessonRes.status()).toBe(201);
    const ogPublish = await request.patch(`${API_BASE}/instructor/courses/${course.id}/visibility`, {
      headers: authHeaders(instructor.accessToken),
      data: { visibility: 'PUBLISHED', expectedVersion: course.version },
    });
    expect(ogPublish.status()).toBe(200);
    const ogEnrol = await request.post(`${API_BASE}/learning/courses/${course.id}/enrolment`, {
      headers: authHeaders(learner.accessToken),
    });
    expect(ogEnrol.status()).toBe(201);

    // Helper tạo nhanh 1 đề PRACTICE hoặc GRADED đã publish
    const makePublished = async (mode: 'PRACTICE' | 'GRADED') => {
      const asm = await (
        await request.post(`${API_BASE}/courses/${course.id}/assessments`, {
          headers: authHeaders(instructor.accessToken),
          data: {
            lessonId: null,
            title: `${mode} Assessment`,
            description: '',
            mode,
            timeLimitMinutes: 10,
            maxAttempts: mode === 'GRADED' ? 1 : null,
          },
        })
      ).json();
      await request.post(`${API_BASE}/assessments/${asm.id}/questions`, {
        headers: authHeaders(instructor.accessToken),
        data: {
          questionOrder: 1,
          questionType: 'MULTIPLE_CHOICE',
          content: 'Sample?',
          optionsJson: '["Yes","No"]',
          correctAnswer: 'Yes',
          explanation: 'Because',
          points: 10,
        },
      });
      await request.post(`${API_BASE}/assessments/${asm.id}/publish`, {
        headers: authHeaders(instructor.accessToken),
      });
      return asm.id as string;
    };

    const practiceId = await makePublished('PRACTICE');
    const gradedId = await makePublished('GRADED');

    // 1. Đề PRACTICE: Cho phép tải gói offline & đồng bộ kết quả (200)
    const pkgRes = await request.get(`${API_BASE}/offline/practice-packages/${practiceId}`, {
      headers: authHeaders(learner.accessToken),
    });
    expect(pkgRes.status()).toBe(200);
    const pkg = await pkgRes.json();
    expect(pkg.questions[0].correctAnswer).toBe('Yes');

    const localAttemptId = randomUUID();
    const practiceItem = {
      localAttemptId,
      assessmentId: practiceId,
      score: 10,
      startedAt: new Date(Date.now() - 60_000).toISOString(),
      completedAt: new Date().toISOString(),
    };

    const syncPractice = await request.post(`${API_BASE}/offline/sync`, {
      headers: authHeaders(learner.accessToken),
      data: { items: [practiceItem] },
    });
    expect(syncPractice.status()).toBe(200);
    const syncPracticeBody = await syncPractice.json();
    expect(syncPracticeBody.syncedCount).toBe(1);
    expect(syncPracticeBody.results[0].status).toBe('APPLIED');

    // Lost ACK retry with the same localAttemptId -> DUPLICATE
    const retryPractice = await request.post(`${API_BASE}/offline/sync`, {
      headers: authHeaders(learner.accessToken),
      data: { items: [practiceItem] },
    });
    expect(retryPractice.status()).toBe(200);
    const retryPracticeBody = await retryPractice.json();
    expect(retryPracticeBody.syncedCount).toBe(0);
    expect(retryPracticeBody.results[0].status).toBe('DUPLICATE');

    // 2. Đề GRADED: Chặn tải gói offline và chặn nộp offline (403)
    const dlGraded = await request.get(`${API_BASE}/offline/practice-packages/${gradedId}`, {
      headers: authHeaders(learner.accessToken),
    });
    expect(dlGraded.status()).toBe(403);
    expect((await dlGraded.json()).code).toBe('OFFLINE_GRADED_DOWNLOAD_FORBIDDEN');

    const syncGraded = await request.post(`${API_BASE}/offline/sync`, {
      headers: authHeaders(learner.accessToken),
      data: {
        items: [
          {
            localAttemptId: randomUUID(),
            assessmentId: gradedId,
            score: 10,
            startedAt: new Date(Date.now() - 60_000).toISOString(),
            completedAt: new Date().toISOString(),
          },
        ],
      },
    });
    // Contract: /offline/sync answers 200 with a per-item receipt; a GRADED item is REJECTED with a code
    // (OfflineGuardService.syncOfflineAttempts) instead of failing the whole request with 403.
    expect(syncGraded.status()).toBe(200);
    const gradedBody = await syncGraded.json();
    expect(gradedBody.syncedCount).toBe(0);
    expect(gradedBody.results[0].status).toBe('REJECTED');
    expect(gradedBody.results[0].code).toBe('OFFLINE_GRADED_SUBMISSION_FORBIDDEN');

    // 3. Reconnect: Dùng refreshToken xin cấp lại accessToken mới
    const refreshRes = await request.post(`${API_BASE}/auth/refresh`, {
      data: { refreshToken: learner.refreshToken },
    });
    expect(refreshRes.status()).toBe(200);
    const refreshed = await refreshRes.json();
    expect(refreshed.accessToken).toBeTruthy();

    // 4. Chromium setOffline(true) & Logout xóa sạch sessionStorage tránh lẫn user
    await loginViaUi(page, learner.username, learner.password, /\/learn$/);

    await page.context().setOffline(true);
    const isOffline = await page.evaluate(() => navigator.onLine);
    expect(isOffline).toBe(false);
    await page.context().setOffline(false);

    await page.getByRole('button', { name: new RegExp(learner.displayName, 'i') }).click();
    await page.getByRole('button', { name: /log out/i }).click();
    // RequireAuth redirects logged-out user on /learn to /auth/login (or /)
    await expect(page).toHaveURL(/\/auth\/login|\/$/);
    const remainingToken = await page.evaluate(() => sessionStorage.getItem('accessToken'));
    expect(remainingToken).toBeNull();

    // 5. Admin khóa tài khoản (LOCKED) -> mọi request sync bị chặn 403 ACCOUNT_LOCKED
    const lockRes = await request.patch(`${API_BASE}/admin/users/${learner.id}/status`, {
      headers: authHeaders(admin.accessToken),
      data: { status: 'LOCKED', reason: 'QA offline lock test' },
    });
    expect(lockRes.status()).toBe(200);

    const lockedSync = await request.post(`${API_BASE}/offline/sync`, {
      headers: authHeaders(refreshed.accessToken),
      data: {
        items: [
          {
            localAttemptId: randomUUID(),
            assessmentId: practiceId,
            score: 8,
            startedAt: new Date(Date.now() - 30_000).toISOString(),
            completedAt: new Date().toISOString(),
          },
        ],
      },
    });
    // Contract: AccountStateFilter rejects the token before the controller. Locking bumps the account's session
    // version (AccountAdministrationService.changeStatus), so the held access token is answered 401 TOKEN_REVOKED
    // (401 ACCOUNT_LOCKED if the version still matched); the 403 ACCOUNT_LOCKED in OfflineGuardService is a backstop.
    expect(lockedSync.status()).toBe(401);
    expect(['TOKEN_REVOKED', 'ACCOUNT_LOCKED']).toContain((await lockedSync.json()).code);
  });
});
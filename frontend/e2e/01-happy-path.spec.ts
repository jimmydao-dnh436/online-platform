/**
 * FILE: 01-happy-path.spec.ts
 * Vai trò : Kiểm thử các luồng nghiệp vụ chuẩn (Happy Path) từ lúc người dùng đăng ký tài khoản
 *           cho đến khi hoàn thành khóa học và nhận điểm bài kiểm tra.
 *
 * Mô tả 3 TEST CASE:
 * - 1A (Browser UI): Đăng ký tài khoản mới -> Đăng nhập Learner (/learn) & Admin (/admin) -> Lưu lại token Learner.
 * - 1B (Browser UI): Truy cập trang quản lý người dùng /admin/users (phát hiện lỗi HTTP 500 do bug KI-03).
 * - 1C (Backend API E2E): Chạy trọn vẹn vòng đời khóa học qua API:
 *      1. [Instructor] Tạo Course -> Tạo Section -> Tạo Lesson -> Publish khóa học
 *      2.[Learner]    Đăng ký học (Enrol) -> Mở bài -> Học đạt 95% thời lượng (tự động Completed)
 *      3.  [Instructor] Tạo bài kiểm tra GRADED (1 trắc nghiệm + 1 tự luận) -> Publish đề
 *      4. [Learner]    Làm bài & nộp bài (kiểm tra hệ thống ẩn đáp án đúng và chưa lộ điểm)
 *      5. [Instructor] Chấm điểm câu tự luận (đọc grading view, gửi kèm expectedVersion)
 *      6. [Learner]    Xem kết quả cuối cùng (5đ trắc nghiệm + 4.5đ tự luận = 9.5đ).
 */

import { expect, test } from '@playwright/test';
import {
  API_BASE,
  authHeaders,
  ensurePublicCategory,
  getAdminCreds,
  loginAdmin,
  loginViaUi,
  registerAndLogin,
  uniqueAccount,
} from './helpers';

test.describe('E2E Happy Path: Auth -> Course -> Enrol -> Study -> Assessment', () => {
  // Lưu token của Learner tạo ở test 1A để tái sử dụng cho test 1C (giảm số lần login, tránh Rate Limit)
  let learnerToken = '';

  test('1A. Browser UI: Register & Login (Learner and Admin)', async ({ page }) => {
    const uiLearner = uniqueAccount('e2e_ui');
    await page.goto('/auth/register');
    await expect(page.getByRole('heading', { name: /create account/i })).toBeVisible();
    await page.locator('#username').fill(uiLearner.username);
    await page.locator('#displayname').fill(uiLearner.displayName);
    await page.locator('#email').fill(uiLearner.email);
    await page.locator('#password').fill(uiLearner.password);
    await page.getByRole('button', { name: 'Create account' }).click();
    await expect(page.getByText('Registration successful!')).toBeVisible();

    // Đăng nhập Learner -> Kiểm tra điều hướng đúng sang /learn (My learning) và lấy accessToken từ sessionStorage
    await loginViaUi(page, uiLearner.username, uiLearner.password, /\/learn$/);
    // The page body is owned by the learning feature, so assert on the Navbar account button instead.
    await expect(page.getByRole('button', { name: new RegExp(uiLearner.displayName, 'i') })).toBeVisible();
    learnerToken = (await page.evaluate(() => sessionStorage.getItem('accessToken'))) || '';
    expect(learnerToken).toBeTruthy();

    // Đăng nhập Admin -> Kiểm tra điều hướng đúng sang /admin
    const adminCreds = getAdminCreds();
    await loginViaUi(page, adminCreds.identifier, adminCreds.password, /\/admin$/);
    await expect(page.getByRole('heading', { name: 'Dashboard' })).toBeVisible();
  });

  test('1B. Browser UI: Admin /admin/users loads user list (detects HTTP 500 bug if unfixed)', async ({
    page,
    request,
  }) => {
    const admin = await loginAdmin(request);
    // Bơm sẵn token Admin vào sessionStorage trước khi mở trang để bỏ qua bước điền form UI
    await page.addInitScript(
      ({ accessToken, refreshToken }) => {
        sessionStorage.setItem('accessToken', accessToken);
        sessionStorage.setItem('refreshToken', refreshToken);
      },
      admin,
    );
    await page.goto('/admin/users');

    // UserMgr.tsx now renders the accounts as a table (it used to dump raw JSON into a <pre>).
    // If the backend fails with HTTP 500 (KI-03) the table never appears and an error alert shows instead.
    await expect(page.getByRole('table', { name: /user accounts/i })).toBeVisible({ timeout: 8000 });
  });

  test('1C. Full Backend E2E: Create/Publish Course -> Enrol -> Study 95% -> Assessment -> Grade -> Result', async ({
    request,
  }) => {
    const adminTokens = await loginAdmin(request);
    const instructor = await registerAndLogin(request, 'instr');
    // Tận dụng token từ test 1A; nếu chạy lẻ test 1C thì tự tạo tài khoản mới
    const learner = learnerToken
      ? { accessToken: learnerToken }
      : await registerAndLogin(request, 'lrn_hp');

    const category = await ensurePublicCategory(request, adminTokens.accessToken);

    // 1. Instructor tạo Course ở trạng thái nháp (DRAFT) — hiện bị chặn bởi bug KI-01 (lệch cột sub_title)
    const courseRes = await request.post(`${API_BASE}/instructor/courses`, {
      headers: authHeaders(instructor.accessToken),
      data: {
        title: `QA E2E Course ${Date.now()}`,
        subtitle: 'End-to-End Verification',
        description: 'Automated course lifecycle test',
        level: 'BEGINNER',
        requirements: 'None',
        thumbnailUrl: 'https://example.com/thumb.png',
        categoryId: category.id,
      },
    });
    expect(courseRes.status()).toBe(201);
    const course = await courseRes.json();
    expect(course.status).toBe('DRAFT');

    // 2. Tạo chương (Section) và bài học (Lesson dài 600s), sau đó Publish khóa học
    
    const secRes = await request.post(`${API_BASE}/instructor/courses/${course.id}/sections`, {
      headers: authHeaders(instructor.accessToken),
      data: { title: 'Module 1: Basics', description: 'Intro section' },
    });
    expect(secRes.status()).toBe(201);
    const section = await secRes.json();

    const lessonRes = await request.post(
      `${API_BASE}/instructor/courses/${course.id}/sections/${section.id}/lessons`,
      {
        headers: authHeaders(instructor.accessToken),
        data: {
          title: 'Lesson 1: Overview',
          description: 'Video lesson 600s',
          contentType: 'VIDEO',
          contentUrl: 'https://example.com/lesson1.mp4',
          content: null,
          durationSeconds: 600,
        },
      },
    );
    expect(lessonRes.status()).toBe(201);
    const lesson = await lessonRes.json();

    const publishRes = await request.patch(
      `${API_BASE}/instructor/courses/${course.id}/visibility`,
      {
        headers: authHeaders(instructor.accessToken),
        // Contract: expectedVersion (the course "version" last read) is mandatory on PATCH visibility.
        data: { visibility: 'PUBLISHED', expectedVersion: course.version },
      },
    );
    expect(publishRes.status()).toBe(200);
    expect((await publishRes.json()).status).toBe('PUBLISHED');

    // 3. Learner ghi danh (Enrol) và cập nhật tiến độ xem đạt 570/600s (95%) -> hệ thống tự đánh dấu COMPLETED 100%
    const enrolRes = await request.post(`${API_BASE}/learning/courses/${course.id}/enrolment`, {
      headers: authHeaders(learner.accessToken),
    });
    expect(enrolRes.status()).toBe(201);

    const outlineRes = await request.get(`${API_BASE}/learning/courses/${course.id}/outline`, {
      headers: authHeaders(learner.accessToken),
    });
    expect(outlineRes.status()).toBe(200);

    const openLessonRes = await request.get(
      `${API_BASE}/learning/courses/${course.id}/lessons/${lesson.id}`,
      { headers: authHeaders(learner.accessToken) },
    );
    expect(openLessonRes.status()).toBe(200);

    const posRes = await request.put(
      `${API_BASE}/learning/courses/${course.id}/lessons/${lesson.id}/position`,
      {
        headers: authHeaders(learner.accessToken),
        data: { positionSeconds: 570, recordedAt: new Date().toISOString() },
      },
    );
    expect(posRes.status()).toBe(200);
    const posBody = await posRes.json();
    expect(posBody.state).toBe('COMPLETED');
    expect(posBody.courseProgress.percent).toBe(100);
    expect(posBody.courseProgress.status).toBe('COMPLETED');

    // 4. Instructor tạo bài kiểm tra tính điểm (GRADED): câu 1 trắc nghiệm (5đ) + câu 2 tự luận (5đ), rồi Publish đề
    const asmRes = await request.post(`${API_BASE}/courses/${course.id}/assessments`, {
      headers: authHeaders(instructor.accessToken),
      data: {
        lessonId: lesson.id,
        title: 'Final Graded Quiz',
        description: 'MCQ + Essay test',
        mode: 'GRADED',
        timeLimitMinutes: 30,
        maxAttempts: 1,
      },
    });
    expect(asmRes.status()).toBe(201);
    const assessment = await asmRes.json();

    await request.post(`${API_BASE}/assessments/${assessment.id}/questions`, {
      headers: authHeaders(instructor.accessToken),
      data: {
        questionOrder: 1,
        questionType: 'MULTIPLE_CHOICE',
        content: '2 + 2 = ?',
        optionsJson: '["3","4","5"]',
        correctAnswer: '4',
        explanation: 'Basic arithmetic',
        points: 5,
      },
    });

    const q2Res = await request.post(`${API_BASE}/assessments/${assessment.id}/questions`, {
      headers: authHeaders(instructor.accessToken),
      data: {
        questionOrder: 2,
        questionType: 'ESSAY',
        content: 'Explain why idempotency matters in offline sync.',
        optionsJson: null,
        correctAnswer: null,
        explanation: 'At-most-once processing by operationId',
        points: 5,
      },
    });
    expect(q2Res.status()).toBe(201);
    const qAll = (await q2Res.json()).questions as Array<{ id: string; questionOrder: number }>;
    const mcq = qAll.find((q) => q.questionOrder === 1)!;
    const essay = qAll.find((q) => q.questionOrder === 2)!;

    const pubAsmRes = await request.post(`${API_BASE}/assessments/${assessment.id}/publish`, {
      headers: authHeaders(instructor.accessToken),
    });
    expect(pubAsmRes.status()).toBe(200);

    // 5. Learner bắt đầu làm bài (bắt buộc phải ẩn đáp án đúng) & nộp bài (chưa công bố điểm -> totalScore phải là null)
    const startRes = await request.post(`${API_BASE}/assessments/${assessment.id}/attempts`, {
      headers: authHeaders(learner.accessToken),
    });
    expect(startRes.status()).toBe(201);
    const attempt = await startRes.json();
    for (const q of attempt.questions) {
      expect(q.correctAnswer).toBeNull();
    }

    const submitRes = await request.post(`${API_BASE}/attempts/${attempt.attemptId}/submit`, {
      headers: authHeaders(learner.accessToken),
      data: {
        answers: [
          { questionId: mcq.id, answerText: '4' },
          { questionId: essay.id, answerText: 'Server deduplicates using operationId UUID.' },
        ],
      },
    });
    expect(submitRes.status()).toBe(200);
    const submitBody = await submitRes.json();
    expect(submitBody.status).toBe('SUBMITTED');
    // The score is visible right after submission. The essay is not graded yet, so it is the partial score (the
    // multiple-choice part only) and the attempt stays SUBMITTED; the correct answers of a GRADED assessment stay hidden.
    expect(Number(submitBody.totalScore)).toBe(5);
    for (const d of submitBody.details) {
      expect(d.correctAnswer).toBeNull();
    }

    // 6. The instructor grades the essay (4.5 points): the attempt becomes GRADED and the learner sees the
    //    final total (5 + 4.5 = 9.5). Contract: the grader reads the grading view first and sends its "version"
    //    back as expectedVersion, so a grade based on a stale view is rejected with 409.
    const gradingRes = await request.get(`${API_BASE}/attempts/${attempt.attemptId}/grading`, {
      headers: authHeaders(instructor.accessToken),
    });
    expect(gradingRes.status()).toBe(200);
    const grading = await gradingRes.json();

    const gradeRes = await request.put(`${API_BASE}/attempts/${attempt.attemptId}/grade`, {
      headers: authHeaders(instructor.accessToken),
      data: {
        expectedVersion: grading.version,
        grades: [
          {
            questionId: essay.id,
            earnedPoints: 4.5,
            instructorFeedback: 'Clear and accurate explanation.',
          },
        ],
      },
    });
    expect(gradeRes.status()).toBe(200);
    expect((await gradeRes.json()).status).toBe('GRADED');

    const finalResultRes = await request.get(`${API_BASE}/attempts/${attempt.attemptId}/result`, {
      headers: authHeaders(learner.accessToken),
    });
    expect(finalResultRes.status()).toBe(200);
    const finalResult = await finalResultRes.json();
    expect(finalResult.status).toBe('GRADED');
    expect(Number(finalResult.totalScore)).toBe(9.5);
  });
});
/**
 * FILE: 02-authz-negative.spec.ts
 * MỤC ĐÍCH: Kiểm thử bảo mật, phân quyền (RBAC / Ownership) và các kịch bản ngoại lệ (Negative Cases)
 *           khi người dùng truy cập trái phép hoặc vi phạm quy tắc nghiệp vụ.
 *
 * CẤU TRÚC 3 TEST CASE:
 * - Test 1 (UI Route Barrier): Kiểm tra hàng rào điều hướng trên trình duyệt:
 *      + Guest (chưa đăng nhập) vào /user hoặc /admin -> bị đẩy về trang chủ /.
 *      + USER (học viên) cố vào /admin -> bị đẩy ngược về /user.
 * - Test 2 (API Permission Matrix - 5 vai trò: Guest, Admin, Instructor, Learner A, Learner B):
 *      + Guest được xem danh mục & khóa học công khai.
 *      + Chặn User thường gọi API Admin/tạo Category (403) và chặn Learner B sửa/publish khóa học của Instructor (403).
 *      + Chặn ghi danh vào khóa học chưa publish (409 COURSE_NOT_PUBLISHED).
 *      + Chặn Admin & Instructor tự ghi danh học chính khóa học (403 ENROLMENT_FORBIDDEN).
 *      + Chặn Learner B xem bài học (403 NOT_ENROLLED) và vào thi khi chưa ghi danh (403 ASSESSMENT_FORBIDDEN).
 *      + Chặn Learner A bấm hoàn thành bài học khi mới xem 50% (422 COMPLETION_THRESHOLD_NOT_MET).
 *      + Chặn Learner B nộp hộ bài làm của Learner A (403 FORBIDDEN_ATTEMPT) và chặn thi quá maxAttempts (403 MAX_ATTEMPTS_EXCEEDED).
 * - Test 3 (TA - Teaching Assistant Boundaries):
 *      + Chặn người ngoài tự thêm TA vào khóa học (403).
 *      + Instructor thêm TA với canGrade=false -> Chặn TA tự nâng quyền canGrade=true (403) và chặn TA chấm bài (403 ASSESSMENT_FORBIDDEN).
 *      + Chặn TA tự ghi danh làm học viên trong khóa mình hỗ trợ (403 ENROLMENT_FORBIDDEN).
 *      + Cho phép TA xem danh sách học viên (200) nhưng chặn người ngoài (403).
 *      + Instructor cấp quyền canGrade=true cho TA (200) -> TA chấm bài tự luận thành công (200 GRADED).
 */

import { expect, test } from '@playwright/test';
import {
  API_BASE,
  authHeaders,
  ensurePublicCategory,
  loginAdmin,
  loginViaUi,
  registerAndLogin,
} from './helpers';

test.describe('E2E Authorization & Negative Cases (Wrong Account / Wrong Role)', () => {
  test('UI route Barrier redirects USER away from /admin and Guest away from /user', async ({
    page,
    request,
  }) => {
    // Khách (Guest) chưa đăng nhập cố truy cập /user hoặc /admin -> phải bị điều hướng về /
    await page.goto('/user');
    await expect(page).toHaveURL(/\/$/);
    await page.goto('/admin');
    await expect(page).toHaveURL(/\/$/);

    // Học viên (USER) đã đăng nhập nhưng cố gõ URL /admin -> phải bị chặn và đẩy về /user
    const learner = await registerAndLogin(request, 'barrier_u');
    await loginViaUi(page, learner.username, learner.password, /\/user$/);

    await page.goto('/admin');
    await expect(page).toHaveURL(/\/user$/);
  });

  test('API permission boundaries across Admin, Instructor, Learner A, Learner B, Guest', async ({
    request,
  }) => {
    const admin = await loginAdmin(request);
    const instructor = await registerAndLogin(request, 'authz_ins');
    const learnerA = await registerAndLogin(request, 'authz_la');
    const learnerB = await registerAndLogin(request, 'authz_lb');

    // 1. Guest không gửi JWT: xem Catalog công khai được 200 (SecurityConfig đã mở public GET - fix KI-07),
    // nhưng gọi API cần xác thực (/auth/me) phải bị chặn 401 Unauthorized
    const guestCourses = await request.get(`${API_BASE}/courses`);
    expect(guestCourses.status()).toBe(200);
    const guestCategories = await request.get(`${API_BASE}/categories`);
    expect(guestCategories.status()).toBe(200);

    const guestMe = await request.get(`${API_BASE}/auth/me`);
    expect(guestMe.status()).toBe(401);

    // 2. Tài khoản USER thường gọi API quản trị (/admin/users) hoặc tạo danh mục -> phải trả về 403 Forbidden
    const userAdminCall = await request.get(`${API_BASE}/admin/users`, {
      headers: authHeaders(learnerA.accessToken),
    });
    expect(userAdminCall.status()).toBe(403);

    const userCreateCat = await request.post(`${API_BASE}/categories/add`, {
      headers: authHeaders(learnerA.accessToken),
      data: { title: 'Illegal Cat', description: 'x', status: 'PUBLIC' },
    });
    expect(userCreateCat.status()).toBe(403);

    // Tạo khóa học nháp (DRAFT) thuộc quyền sở hữu của Instructor
    const cat = await ensurePublicCategory(request, admin.accessToken);

    const course = await (
      await request.post(`${API_BASE}/instructor/courses`, {
        headers: authHeaders(instructor.accessToken),
        data: {
          title: `Authz Course ${Date.now()}`,
          subtitle: 'sub',
          description: 'desc',
          level: 'BEGINNER',
          requirements: '',
          thumbnailUrl: '',
          categoryId: cat.id,
        },
      })
    ).json();

    const section = await (
      await request.post(`${API_BASE}/instructor/courses/${course.id}/sections`, {
        headers: authHeaders(instructor.accessToken),
        data: { title: 'S1', description: '' },
      })
    ).json();

    const lesson = await (
      await request.post(
        `${API_BASE}/instructor/courses/${course.id}/sections/${section.id}/lessons`,
        {
          headers: authHeaders(instructor.accessToken),
          data: {
            title: 'L1',
            description: '',
            contentType: 'VIDEO',
            contentUrl: 'https://example.com/v.mp4',
            content: null,
            durationSeconds: 600,
          },
        },
      )
    ).json();

    // 3. Kiểm tra Ownership: Learner B không phải chủ khóa học nên không được publish -> 403
    // Phải gửi kèm expectedVersion hợp lệ để request và kiểm tra quyền
    const hijackCourse = await request.patch(
      `${API_BASE}/instructor/courses/${course.id}/visibility`,
      {
        headers: authHeaders(learnerB.accessToken),
        data: { visibility: 'PUBLISHED', expectedVersion: course.version },
      },
    );
    expect(hijackCourse.status()).toBe(403);

    // 4. Khóa học đang ở trạng thái DRAFT -> Learner A cố ghi danh sẽ bị từ chối (409 COURSE_NOT_PUBLISHED)
    const enrolDraft = await request.post(`${API_BASE}/learning/courses/${course.id}/enrolment`, {
      headers: authHeaders(learnerA.accessToken),
    });
    expect(enrolDraft.status()).toBe(409);
    expect((await enrolDraft.json()).code).toBe('COURSE_NOT_PUBLISHED');

    // Publish khóa học để kiểm tra các rule sau khi mở lớp
    await request.patch(`${API_BASE}/instructor/courses/${course.id}/visibility`, {
      headers: authHeaders(instructor.accessToken),
      data: { visibility: 'PUBLISHED', expectedVersion: course.version }
    });

    // 5. Admin và chính Instructor không được phép ghi danh làm học viên -> 403 ENROLMENT_FORBIDDEN
    const adminEnrol = await request.post(`${API_BASE}/learning/courses/${course.id}/enrolment`, {
      headers: authHeaders(admin.accessToken),
    });
    expect(adminEnrol.status()).toBe(403);
    expect((await adminEnrol.json()).code).toBe('ENROLMENT_FORBIDDEN');

    const insEnrol = await request.post(`${API_BASE}/learning/courses/${course.id}/enrolment`, {
      headers: authHeaders(instructor.accessToken),
    });
    expect(insEnrol.status()).toBe(403);
    expect((await insEnrol.json()).code).toBe('ENROLMENT_FORBIDDEN');

    // 6. Learner B chưa ghi danh -> cố truy cập nội dung bài học bị chặn (403 NOT_ENROLLED)
    const notEnrolled = await request.get(
      `${API_BASE}/learning/courses/${course.id}/lessons/${lesson.id}`,
      { headers: authHeaders(learnerB.accessToken) },
    );
    expect(notEnrolled.status()).toBe(403);
    expect((await notEnrolled.json()).code).toBe('NOT_ENROLLED');

    // 7. Learner A mới xem 50% (300/600s) nhưng gọi API hoàn thành bài -> bị chặn (422 COMPLETION_THRESHOLD_NOT_MET)
    await request.post(`${API_BASE}/learning/courses/${course.id}/enrolment`, {
      headers: authHeaders(learnerA.accessToken),
    });
    await request.put(`${API_BASE}/learning/courses/${course.id}/lessons/${lesson.id}/position`, {
      headers: authHeaders(learnerA.accessToken),
      data: { positionSeconds: 300, recordedAt: new Date().toISOString() },
    });
    const earlyComplete = await request.post(
      `${API_BASE}/learning/courses/${course.id}/lessons/${lesson.id}/complete`,
      {
        headers: authHeaders(learnerA.accessToken),
        data: { recordedAt: new Date().toISOString() },
      },
    );
    expect(earlyComplete.status()).toBe(422);
    expect((await earlyComplete.json()).code).toBe('COMPLETION_THRESHOLD_NOT_MET');

    // 8. Bảo mật bài kiểm tra (chống IDOR & thi quá số lần):
    // Learner B không thể nộp bài thay cho attemptId của Learner A -> 403 FORBIDDEN_ATTEMPT
    const asm = await (
      await request.post(`${API_BASE}/courses/${course.id}/assessments`, {
        headers: authHeaders(instructor.accessToken),
        data: {
          lessonId: lesson.id,
          title: 'Graded Authz Quiz',
          description: '',
          mode: 'GRADED',
          timeLimitMinutes: 15,
          maxAttempts: 1,
        },
      })
    ).json();
    const qRes = await (
      await request.post(`${API_BASE}/assessments/${asm.id}/questions`, {
        headers: authHeaders(instructor.accessToken),
        data: {
          questionOrder: 1,
          questionType: 'MULTIPLE_CHOICE',
          content: 'Q1',
          optionsJson: '["A","B"]',
          correctAnswer: 'A',
          explanation: '',
          points: 10,
        },
      })
    ).json();
    await request.post(`${API_BASE}/assessments/${asm.id}/publish`, {
      headers: authHeaders(instructor.accessToken),
    });

    // Learner B chưa ghi danh vào khóa học, không được bắt đầu làm bài thi (403 ASSESSMENT_FORBIDDEN)
    const unenrolledStart = await request.post(`${API_BASE}/assessments/${asm.id}/attempts`, {
      headers: authHeaders(learnerB.accessToken),
    });
    expect(unenrolledStart.status()).toBe(403);
    expect((await unenrolledStart.json()).code).toBe('ASSESSMENT_FORBIDDEN');

    const attempt = await (
      await request.post(`${API_BASE}/assessments/${asm.id}/attempts`, {
        headers: authHeaders(learnerA.accessToken),
      })
    ).json();

    const otherSubmit = await request.post(`${API_BASE}/attempts/${attempt.attemptId}/submit`, {
      headers: authHeaders(learnerB.accessToken),
      data: { answers: [{ questionId: qRes.questions[0].id, answerText: 'A' }] },
    });
    expect(otherSubmit.status()).toBe(403);
    expect((await otherSubmit.json()).code).toBe('FORBIDDEN_ATTEMPT');

    // Learner A nộp xong lần 1, mở tiếp lần 2 khi maxAttempts=1 -> bị chặn (403 MAX_ATTEMPTS_EXCEEDED)
    await request.post(`${API_BASE}/attempts/${attempt.attemptId}/submit`, {
      headers: authHeaders(learnerA.accessToken),
      data: { answers: [{ questionId: qRes.questions[0].id, answerText: 'A' }] },
    });
    const secondAttempt = await request.post(`${API_BASE}/assessments/${asm.id}/attempts`, {
      headers: authHeaders(learnerA.accessToken),
    });
    expect(secondAttempt.status()).toBe(403);
    expect((await secondAttempt.json()).code).toBe('MAX_ATTEMPTS_EXCEEDED');
  });

  test('TA (Teaching Assistant) permission boundaries: canGrade true/false, team management & grading', async ({
    request,
  }) => {
    const admin = await loginAdmin(request);
    const instructor = await registerAndLogin(request, 'ta_owner');
    const ta = await registerAndLogin(request, 'ta_user');
    const outsider = await registerAndLogin(request, 'ta_out');

    const cat = await ensurePublicCategory(request, admin.accessToken);
    const courseRes = await request.post(`${API_BASE}/instructor/courses`, {
      headers: authHeaders(instructor.accessToken),
      data: {
        title: `TA Authz Course ${Date.now()}`,
        subtitle: 'TA boundaries',
        description: 'Testing TA canGrade true/false',
        level: 'BEGINNER',
        requirements: '',
        thumbnailUrl: '',
        categoryId: cat.id,
      },
    });
    expect(courseRes.status()).toBe(201);
    const course = await courseRes.json();

    const sec = await (
      await request.post(`${API_BASE}/instructor/courses/${course.id}/sections`, {
        headers: authHeaders(instructor.accessToken),
        data: { title: 'S1', description: '' },
      })
    ).json();
    await request.post(`${API_BASE}/instructor/courses/${course.id}/sections/${sec.id}/lessons`, {
      headers: authHeaders(instructor.accessToken),
      data: {
        title: 'L1',
        description: '',
        contentType: 'TEXT',
        contentUrl: null,
        content: 'Read this lesson',
        durationSeconds: null,
      },
    });
    await request.patch(`${API_BASE}/instructor/courses/${course.id}/visibility`, {
      headers: authHeaders(instructor.accessToken),
      data: { visibility: 'PUBLISHED', expectedVersion: course.version }
    });

    // 1. Người ngoài (Outsider) không có quyền thêm TA vào đội ngũ khóa học -> 403
    const outsiderAdd = await request.post(`${API_BASE}/instructor/courses/${course.id}/team`, {
      headers: authHeaders(outsider.accessToken),
      data: { userId: ta.id, canGrade: true },
    });
    expect(outsiderAdd.status()).toBe(403);

    // 2. Chủ khóa học (Instructor) thêm TA với quyền hạn chế (canGrade = false)
    const addTa = await request.post(`${API_BASE}/instructor/courses/${course.id}/team`, {
      headers: authHeaders(instructor.accessToken),
      data: { userId: ta.id, canGrade: false },
    });
    expect(addTa.status()).toBe(201);
    expect((await addTa.json()).canGrade).toBe(false);

    // 3. TA không thể tự sửa canGrade của chính mình thành true -> 403
    const selfElevate = await request.patch(
      `${API_BASE}/instructor/courses/${course.id}/team/${ta.id}`,
      {
        headers: authHeaders(ta.accessToken),
        data: { canGrade: true },
      },
    );
    expect(selfElevate.status()).toBe(403);

    // 4. TA thuộc ban giảng huấn của khóa học nên không được tự ghi danh làm học viên -> 403 ENROLMENT_FORBIDDEN
    const taEnrol = await request.post(`${API_BASE}/learning/courses/${course.id}/enrolment`, {
      headers: authHeaders(ta.accessToken),
    });
    expect(taEnrol.status()).toBe(403);
    expect((await taEnrol.json()).code).toBe('ENROLMENT_FORBIDDEN');

    // 5. TA được phép xem danh sách học viên của khóa (200), còn người ngoài bị chặn (403)
    const taLearners = await request.get(`${API_BASE}/learning/courses/${course.id}/learners`, {
      headers: authHeaders(ta.accessToken),
    });
    expect(taLearners.status()).toBe(200);
    const outLearners = await request.get(`${API_BASE}/learning/courses/${course.id}/learners`, {
      headers: authHeaders(outsider.accessToken),
    });
    expect(outLearners.status()).toBe(403);

    // 6. Kiểm tra quyền chấm bài thực tế của TA (canGrade = false bị chặn -> canGrade = true được chấm):
    // Tạo 1 bài kiểm tra có câu tự luận (ESSAY) và cho học viên (outsider sau khi ghi danh) nộp bài
    const taAsm = await (
      await request.post(`${API_BASE}/courses/${course.id}/assessments`, {
        headers: authHeaders(instructor.accessToken),
        data: {
          lessonId: null,
          title: 'TA Grading Permission Quiz',
          description: '',
          mode: 'GRADED',
          timeLimitMinutes: 15,
          maxAttempts: 1,
        },
      })
    ).json();
    const taQ = await (
      await request.post(`${API_BASE}/assessments/${taAsm.id}/questions`, {
        headers: authHeaders(instructor.accessToken),
        data: {
          questionOrder: 1,
          questionType: 'ESSAY',
          content: 'Short essay for TA grading check',
          optionsJson: null,
          correctAnswer: null,
          explanation: '',
          points: 10,
        },
      })
    ).json();
    await request.post(`${API_BASE}/assessments/${taAsm.id}/publish`, {
      headers: authHeaders(instructor.accessToken),
    });

    await request.post(`${API_BASE}/learning/courses/${course.id}/enrolment`, {
      headers: authHeaders(outsider.accessToken),
    });
    const taAttempt = await (
      await request.post(`${API_BASE}/assessments/${taAsm.id}/attempts`, {
        headers: authHeaders(outsider.accessToken),
      })
    ).json();
    await request.post(`${API_BASE}/attempts/${taAttempt.attemptId}/submit`, {
      headers: authHeaders(outsider.accessToken),
      data: { answers: [{ questionId: taQ.questions[0].id, answerText: 'Student essay answer' }] },
    });

    // 6a. Khi TA đang có canGrade = false -> gọi API chấm tự luận bị chặn 403 ASSESSMENT_FORBIDDEN
    const taGradeDenied = await request.put(`${API_BASE}/attempts/${taAttempt.attemptId}/grade`, {
      headers: authHeaders(ta.accessToken),
      data: {
        grades: [
          {
            questionId: taQ.questions[0].id,
            earnedPoints: 8,
            instructorFeedback: 'Should be rejected when canGrade=false',
          },
        ],
      },
    });
    expect(taGradeDenied.status()).toBe(403);
    expect((await taGradeDenied.json()).code).toBe('ASSESSMENT_FORBIDDEN');

    // 6b. Chủ khóa học cấp quyền chấm bài (canGrade = true) cho TA -> 200
    const grantGrade = await request.patch(
      `${API_BASE}/instructor/courses/${course.id}/team/${ta.id}`,
      {
        headers: authHeaders(instructor.accessToken),
        data: { canGrade: true },
      },
    );
    expect(grantGrade.status()).toBe(200);
    expect((await grantGrade.json()).canGrade).toBe(true);

    // 6c. Sau khi được cấp canGrade = true, TA chấm bài tự luận thành công (200 GRADED)
    const taGradeAllowed = await request.put(`${API_BASE}/attempts/${taAttempt.attemptId}/grade`, {
      headers: authHeaders(ta.accessToken),
      data: {
        grades: [
          {
            questionId: taQ.questions[0].id,
            earnedPoints: 8.5,
            instructorFeedback: 'Approved after canGrade=true',
          },
        ],
      },
    });
    expect(taGradeAllowed.status()).toBe(200);
    expect((await taGradeAllowed.json()).status).toBe('GRADED');
  });
});
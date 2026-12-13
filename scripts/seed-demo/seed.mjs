#!/usr/bin/env node
/**
 * Manual, API-based sample-data loader. It follows the same validation, authorization, and publication path as UI.
 * It never writes to the database directly and never prints credentials or tokens.
 */
import { accounts, categories, courses } from './content.mjs';

const args = new Set(process.argv.slice(2));
const checkOnly = args.has('--check');
const allowRemote = args.has('--allow-remote');
const base = (process.env.SEED_API_BASE_URL || 'http://localhost:8080/api/v1').replace(/\/+$/, '');
const accountPassword = process.env.SEED_ACCOUNT_PASSWORD;

function assert(condition, message) {
  if (!condition) throw new Error(message);
}

function validateContent() {
  const names = new Set();
  let lessonCount = 0;
  let questionCount = 0;
  for (const course of courses) {
    assert(!names.has(course.title), `Duplicate course title: ${course.title}`);
    names.add(course.title);
    assert(categories.some((category) => category.title === course.category), `Unknown category: ${course.category}`);
    assert(course.title.length <= 200 && course.description.length >= 80, `Incomplete course: ${course.title}`);
    assert(course.sections.length >= 1, `No sections: ${course.title}`);
    const sectionTitles = new Set();
    for (const section of course.sections) {
      assert(!sectionTitles.has(section.title), `Duplicate section: ${section.title}`);
      sectionTitles.add(section.title);
      assert(section.lessons.length >= 1, `Empty section: ${section.title}`);
      const lessonTitles = new Set();
      for (const lesson of section.lessons) {
        assert(!lessonTitles.has(lesson.title), `Duplicate lesson: ${lesson.title}`);
        lessonTitles.add(lesson.title);
        const type = lesson.contentType || 'TEXT';
        if (type === 'TEXT') {
          assert(lesson.content && lesson.content.length >= 300, `Lesson content is too short: ${lesson.title}`);
        } else {
          assert(typeof lesson.contentUrl === 'string' && lesson.contentUrl.startsWith('https://'),
            `Lesson ${lesson.title} (${type}) requires an https:// contentUrl`);
        }
        lessonCount++;
      }
    }
    const assessmentTitles = new Set();
    for (const assessment of course.assessments) {
      assert(!assessmentTitles.has(assessment.title), `Duplicate assessment: ${assessment.title}`);
      assessmentTitles.add(assessment.title);
      assert(assessment.questions.length >= 1, `Empty assessment: ${assessment.title}`);
      for (const question of assessment.questions) {
        if (question.type !== 'ESSAY') {
          assert(question.options?.length >= 2, `Missing options: ${question.content}`);
          assert(question.options.includes(question.answer), `Answer is not an option: ${question.content}`);
        }
        questionCount++;
      }
    }
  }
  console.log(`Content valid: ${categories.length} categories, ${courses.length} courses, ${lessonCount} lessons, ${questionCount} questions.`);
}

class HttpError extends Error {
  constructor(status, code, detail, path) {
    super(`${status} ${code || 'HTTP_ERROR'} at ${path}${detail ? `: ${detail}` : ''}`);
    this.status = status;
    this.code = code;
  }
}

const pause = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function request(method, path, { token, body } = {}) {
  for (let attempt = 0; attempt < 3; attempt++) {
    const response = await fetch(base + path, {
      method,
      headers: {
        ...(body === undefined ? {} : { 'Content-Type': 'application/json' }),
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
      },
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    if (response.status === 429 && attempt < 2) {
      const retryAfter = Number(response.headers.get('Retry-After'));
      const delay = Number.isFinite(retryAfter) && retryAfter > 0 ? retryAfter * 1000 : 65_000;
      console.log(`Authentication rate limit reached; retrying after ${Math.ceil(delay / 1000)} seconds.`);
      await pause(delay);
      continue;
    }
    const raw = await response.text();
    let data;
    try { data = raw ? JSON.parse(raw) : null; } catch { data = null; }
    if (!response.ok) throw new HttpError(response.status, data?.code, data?.detail, path);
    return data;
  }
  throw new Error(`Request retry limit reached at ${path}`);
}

async function login(identifier, password) {
  const result = await request('POST', '/auth/login', { body: { identifier, password } });
  assert(result?.accessToken, `Login returned no access token for ${identifier}`);
  return result.accessToken;
}

async function ensureAccount(profile) {
  try {
    await request('POST', '/auth/register', { body: { ...profile, password: accountPassword } });
    console.log(`Created account ${profile.username}.`);
  } catch (error) {
    if (!(error instanceof HttpError && error.status === 409)) throw error;
    console.log(`Account ${profile.username} already exists; checking its credentials.`);
  }
  return login(profile.username, accountPassword);
}

async function allPages(path, token) {
  const result = [];
  for (let page = 0; ; page++) {
    const join = path.includes('?') ? '&' : '?';
    const data = await request('GET', `${path}${join}page=${page}&size=50`, { token });
    assert(Array.isArray(data?.content), `Expected paged content at ${path}`);
    result.push(...data.content);
    if (page + 1 >= data.page.totalPages) return result;
  }
}

async function ensureCategories(adminToken) {
  const existing = await allPages('/admin/categories', adminToken);
  const ids = new Map();
  for (const category of categories) {
    let found = existing.find((row) => row.title === category.title);
    if (found && found.status !== 'PUBLIC') {
      throw new Error(`Category "${category.title}" already exists as PRIVATE; review it manually before seeding.`);
    }
    if (!found) {
      found = await request('POST', '/categories/add', {
        token: adminToken,
        body: { ...category, status: 'PUBLIC' },
      });
      console.log(`Created category ${category.title}.`);
    }
    ids.set(category.title, found.id);
  }
  return ids;
}

async function ensureCourse(course, categoryIds, instructorToken) {
  const matches = await allPages(`/instructor/courses?q=${encodeURIComponent(course.title)}`, instructorToken);
  let found = matches.find((row) => row.title === course.title);
  if (!found) {
    found = await request('POST', '/instructor/courses', {
      token: instructorToken,
      body: {
        title: course.title,
        subtitle: course.subtitle,
        description: course.description,
        level: course.level,
        requirements: course.requirements,
        thumbnailUrl: course.thumbnailUrl ?? null,
        categoryId: categoryIds.get(course.category),
      },
    });
    console.log(`Created course ${course.title}.`);
  }
  const courseId = found.id;
  const sectionPath = `/instructor/courses/${courseId}/sections`;
  let existingSections = await request('GET', sectionPath, { token: instructorToken });
  assert(Array.isArray(existingSections), `Expected sections for ${course.title}`);
  for (const section of course.sections) {
    let current = existingSections.find((row) => row.title === section.title);
    if (!current) {
      assert(found.status === 'DRAFT', `Published course ${course.title} is missing a section; review it manually.`);
      current = await request('POST', sectionPath, {
        token: instructorToken,
        body: { title: section.title, description: section.description },
      });
      console.log(`Added section ${section.title}.`);
    }
    for (const lesson of section.lessons) {
      if (current.lessons?.some((row) => row.title === lesson.title)) continue;
      assert(found.status === 'DRAFT', `Published course ${course.title} is missing a lesson; review it manually.`);
      const type = lesson.contentType || 'TEXT';
      const lessonBody = type === 'TEXT'
        ? {
            title: lesson.title,
            description: lesson.description,
            contentType: 'TEXT',
            content: lesson.content,
            durationSeconds: lesson.durationSeconds ?? 600,
          }
        : {
            title: lesson.title,
            description: lesson.description,
            contentType: type,
            contentUrl: lesson.contentUrl,
            ...(lesson.durationSeconds ? { durationSeconds: lesson.durationSeconds } : {}),
          };
      await request('POST', `${sectionPath}/${current.id}/lessons`, {
        token: instructorToken,
        body: lessonBody,
      });
      console.log(`Added lesson ${lesson.title}.`);
    }
    existingSections = await request('GET', sectionPath, { token: instructorToken });
  }
  if (found.status === 'DRAFT') {
    const current = await request('GET', `/instructor/courses/${courseId}`, { token: instructorToken });
    await request('PATCH', `/instructor/courses/${courseId}/visibility`, {
      token: instructorToken,
      body: { visibility: 'PUBLISHED', expectedVersion: current.version },
    });
    console.log(`Published course ${course.title}.`);
  } else {
    assert(found.status === 'PUBLISHED', `Course ${course.title} is ${found.status}; review it manually.`);
  }
  await ensureAssessments(courseId, course, instructorToken);
  return courseId;
}

async function ensureAssessments(courseId, course, instructorToken) {
  const existing = await allPages(`/courses/${courseId}/assessments`, instructorToken);
  for (const assessment of course.assessments) {
    let current = existing.find((row) => row.title === assessment.title);
    if (!current) {
      current = await request('POST', `/courses/${courseId}/assessments`, {
        token: instructorToken,
        body: {
          title: assessment.title,
          description: assessment.description,
          mode: assessment.mode,
          timeLimitMinutes: assessment.timeLimitMinutes ?? null,
          maxAttempts: assessment.maxAttempts ?? null,
        },
      });
      console.log(`Created assessment ${assessment.title}.`);
    }
    if (current.status === 'PUBLISHED') continue;
    const storedPoints = Number(current.totalPoints);
    assert(storedPoints === 0,
      `Assessment ${assessment.title} is partly authored; review it manually to avoid publishing the wrong questions.`);
    for (const [index, question] of assessment.questions.entries()) {
      await request('POST', `/assessments/${current.id}/questions`, {
        token: instructorToken,
        body: {
          questionOrder: index + 1,
          questionType: question.type || 'MULTIPLE_CHOICE',
          content: question.content,
          optionsJson: question.options ? JSON.stringify(question.options) : null,
          correctAnswer: question.answer || null,
          explanation: question.explanation || null,
          points: question.points,
        },
      });
    }
    console.log(`Added ${assessment.questions.length} questions to ${assessment.title}.`);
    await request('POST', `/assessments/${current.id}/publish`, { token: instructorToken });
    console.log(`Published assessment ${assessment.title}.`);
  }
}

async function ensureEnrolment(courseId, learnerToken) {
  try {
    await request('POST', `/learning/courses/${courseId}/enrolment`, { token: learnerToken });
    console.log(`Enrolled learner in course ${courseId}.`);
  } catch (error) {
    if (!(error instanceof HttpError && error.status === 409 && error.code === 'ALREADY_ENROLLED')) throw error;
  }
}

async function main() {
  validateContent();
  if (checkOnly) return;
  const url = new URL(base);
  const local = ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname);
  assert(local || allowRemote, 'Remote API seeding requires --allow-remote. Use a disposable or explicitly approved environment.');
  assert(url.pathname.endsWith('/api/v1'), 'SEED_API_BASE_URL must end in /api/v1.');
  assert(process.env.SEED_ADMIN_IDENTIFIER && process.env.SEED_ADMIN_PASSWORD,
    'Set SEED_ADMIN_IDENTIFIER and SEED_ADMIN_PASSWORD for an existing ADMIN account.');
  assert(accountPassword && /^(?=.*[A-Z])(?=.*\d)(?=.*[!-/:-@[-`{-~])[ -~]{8,72}$/.test(accountPassword),
    'SEED_ACCOUNT_PASSWORD must be 8-72 ASCII characters with uppercase, digit, and punctuation.');
  const adminToken = await login(process.env.SEED_ADMIN_IDENTIFIER, process.env.SEED_ADMIN_PASSWORD);
  const instructorToken = await ensureAccount(accounts.instructor);
  const learnerToken = await ensureAccount(accounts.learner);
  const categoryIds = await ensureCategories(adminToken);
  for (const course of courses) {
    const id = await ensureCourse(course, categoryIds, instructorToken);
    await ensureEnrolment(id, learnerToken);
    const publicPage = await request('GET', `/courses?keyword=${encodeURIComponent(course.title)}&size=5`);
    assert(publicPage?.content?.some((row) => row.id === id), `Course ${course.title} is missing from the public catalogue.`);
  }
  console.log('Sample data is ready. Sign in with the two sample usernames and the password supplied through SEED_ACCOUNT_PASSWORD.');
}

main().catch((error) => {
  console.error(error instanceof HttpError ? error.message : `Seed stopped: ${error.message}`);
  process.exitCode = 1;
});

// Lesson discussions, content reports and administrator moderation through the public API, so the
// discussion threads, the admin Reports, Audit log and Users screens and the dashboard have data.
import { ensureAccounts } from './accounts.mjs';
import { ensureCourses } from './catalog.mjs';
import { section, text, thumbnail } from './lesson-kit.mjs';

const JAVA = '[Demo] Java Programming from Zero';

// `lesson` is the position of the lesson in course order (0 = first). The author must be enrolled in the course
// (see ENROLMENTS); replies may also come from the course owner. `key` lets a report point at the comment.
export const THREADS = [
  {
    key: 'jdk-question', course: JAVA, lesson: 0, author: 'demo_learner4',
    content: 'Do I need to install the JDK before the first exercise, or is an online editor enough?',
    replies: [
      { author: 'demo_instructor1',
        content: 'An online editor is fine for chapter 1. Install JDK 21 before chapter 2, where we compile from the terminal.' },
      { author: 'demo_learner11', content: 'Thanks, I was wondering the same thing.' },
    ],
  },
  {
    key: 'types-thanks', course: JAVA, lesson: 1, author: 'demo_learner5',
    content: 'The explanation of types finally made sense to me. Thank you!',
  },
  {
    key: 'rude', course: JAVA, lesson: 0, author: 'demo_learner14',
    content: 'This lesson is a waste of time. Whoever made it has no idea what they are doing.',
  },
  {
    key: 'where-having', course: '[Demo] SQL for Beginners', lesson: 1, author: 'demo_learner7',
    content: 'What is the difference between WHERE and HAVING? They look the same to me.',
    replies: [
      { author: 'demo_instructor3',
        content: 'WHERE filters rows before grouping; HAVING filters the groups after GROUP BY. Chapter 2 has an example.' },
      { author: 'demo_learner13', content: 'That example helped me too, thanks.' },
    ],
  },
  {
    key: 'form-example', course: '[Demo] Web Development Basics', lesson: 2, author: 'demo_learner2',
    content: 'Could you add an example of a contact form that uses semantic elements?',
    replies: [{ author: 'demo_instructor1', content: 'Good idea. A form example will be added to chapter 3.' }],
  },
  {
    key: 'commit-language', course: '[Demo] Git and GitHub for Teams', lesson: 1, author: 'demo_learner6',
    content: 'Should commit messages be in English even if everyone in the team speaks Vietnamese?',
    replies: [
      { author: 'demo_instructor3',
        content: 'Use a language that the whole team and future maintainers can read. For a graded or open-source project, English is the safest choice.' },
    ],
  },
];

// Reports left OPEN, so the administrator can resolve one live: remove the insult, dismiss the weak report.
export const OPEN_REPORTS = [
  { comment: 'rude', reporter: 'demo_learner10', reason: 'Insults the instructor and adds nothing to the discussion.' },
  { comment: 'types-thanks', reporter: 'demo_learner11', reason: 'Off-topic.' },
];

// A spam account that the administrator has already dealt with: its comment was removed after a report, its
// course was hidden and the account was locked. These three actions fill the audit log.
export const SPAMMER = { username: 'demo_spammer', displayName: 'Demo Spam Account', email: 'demo_spammer@example.com' };

export const SPAM_COURSE = {
  title: '[Demo] Crypto Signals: Double Your Money in 7 Days',
  subtitle: 'Guaranteed profit every week',
  description: 'Join our private signal group and double your money in seven days. Limited places, join now.',
  requirements: 'None. Just a phone and a wallet.',
  level: 'BEGINNER',
  category: 'Business',
  owner: SPAMMER.username,
  publish: true,
  thumbnailUrl: thumbnail('crypto-signals'),
  sections: [
    section('Getting the signals', 'How to join the group.',
      text('Join the private group', 'Daily signals.', 'Send us a message to receive the daily signals.')),
  ],
};

export const SPAM = {
  course: JAVA, lesson: 0,
  content: 'Earn 500 USD a day from home with our crypto signals! Join the Quick Profit Club today.',
  reporter: 'demo_learner4',
  reason: 'Spam advertising an outside service.',
  resolutionNote: 'Spam removed. The account was locked.',
  hideReason: 'Misleading financial promises from a spam account.',
  lockReason: 'Posted spam in course discussions.',
};

/** Lesson id of the n-th lesson (course order), read from the learner's own outline. */
async function lessonIdOf(client, session, courseId, index) {
  const outline = (await client.call(session, 'GET', `/learning/courses/${courseId}/outline`)).data;
  const lesson = outline.chapters.flatMap((chapter) => chapter.lessons)[index];
  if (!lesson) throw new Error(`Course ${courseId} has no lesson at position ${index}`);
  return lesson.lessonId;
}

/**
 * Posts a comment (or a reply when parentId is set) unless the same text is already there, so a re-run
 * adds nothing. A comment removed by moderation is not listed, so it is posted again on the next run.
 */
async function ensureComment(client, session, lessonId, content, parentId) {
  const roots = (await client.call(session, 'GET', `/lessons/${lessonId}/discussion?size=50`)).data.content;
  const pool = parentId ? (roots.find((c) => c.id === parentId)?.replies ?? []) : roots;
  const found = pool.find((c) => c.content === content);
  if (found) return { comment: found, created: false };
  const body = parentId ? { content, parentCommentId: parentId } : { content };
  const made = (await client.call(session, 'POST', `/lessons/${lessonId}/discussion`, body)).data;
  return { comment: made, created: true };
}

/** Reports a comment; an open report by the same user answers 409 ALREADY_REPORTED and is kept as it is. */
async function ensureReport(client, session, commentId, reason) {
  const out = await client.call(session, 'POST', `/comments/${commentId}/reports`, { reason }, [409]);
  if (out.status === 409 && out.data?.code !== 'ALREADY_REPORTED') {
    throw new Error(`Report refused: 409 ${out.data?.code ?? ''}`);
  }
  return out.status === 409 ? null : out.data;
}

async function findUser(client, admin, username) {
  const page = (await client.call(admin, 'GET', `/admin/users?q=${encodeURIComponent(username)}&size=50`)).data;
  return page.content.find((u) => u.username === username) ?? null;
}

async function findAdminCourse(client, admin, title) {
  const page = (await client.call(admin, 'GET', `/admin/courses?q=${encodeURIComponent(title)}&size=50`)).data;
  return page.content.find((c) => c.title === title) ?? null;
}

/** Comments and open reports from learners; needs no administrator. */
async function ensureDiscussions(client, sessions, courseIds, stats, log) {
  const byKey = new Map();
  for (const thread of THREADS) {
    const author = sessions.get(thread.author);
    const lessonId = await lessonIdOf(client, author, courseIds.get(thread.course), thread.lesson);
    const root = await ensureComment(client, author, lessonId, thread.content);
    if (root.created) stats.comments++;
    byKey.set(thread.key, root.comment);
    for (const reply of thread.replies ?? []) {
      const made = await ensureComment(client, sessions.get(reply.author), lessonId, reply.content, root.comment.id);
      if (made.created) stats.comments++;
    }
    log(`  discussion ${thread.key} (${thread.course}): ${1 + (thread.replies?.length ?? 0)} comments`);
  }
  for (const report of OPEN_REPORTS) {
    const made = await ensureReport(client, sessions.get(report.reporter), byKey.get(report.comment).id, report.reason);
    if (made) stats.reports++;
    log(`  report on ${report.comment} by ${report.reporter}: ${made ? 'created' : 'already open'}`);
  }
}

/** The spam account story; needs the administrator session. Skipped once the account is locked. */
async function ensureSpamModeration(client, admin, sessions, courseIds, categoryIds, password, stats, log) {
  const existing = await findUser(client, admin, SPAMMER.username);
  if (existing?.status === 'LOCKED') {
    log(`  ${SPAMMER.username}: already locked, moderation story left as it is`);
    return;
  }
  const { sessions: spamSessions } = await ensureAccounts(client, [SPAMMER], password, log);
  const spammer = spamSessions.get(SPAMMER.username);
  await ensureCourses(client, [SPAM_COURSE], categoryIds, spamSessions, log);

  const target = courseIds.get(SPAM.course);
  await client.call(spammer, 'POST', `/learning/courses/${target}/enrolment`, undefined, [409]);
  const lessonId = await lessonIdOf(client, spammer, target, SPAM.lesson);
  const posted = await ensureComment(client, spammer, lessonId, SPAM.content);
  if (posted.created) stats.comments++;
  const { comment } = posted;

  let report = await ensureReport(client, sessions.get(SPAM.reporter), comment.id, SPAM.reason);
  if (!report) {
    // Already reported by an interrupted earlier run: find that open report instead of creating another.
    const open = (await client.call(admin, 'GET', '/admin/reports?status=OPEN&size=50')).data.content;
    report = open.find((r) => r.commentId === comment.id) ?? null;
  } else {
    stats.reports++;
  }
  if (report) {
    await client.call(admin, 'POST', `/admin/reports/${report.id}/resolution`,
      { decision: 'REMOVE_CONTENT', note: SPAM.resolutionNote });
    stats.actions++;
    log('  spam comment: reported and removed by the administrator');
  }

  const course = await findAdminCourse(client, admin, SPAM_COURSE.title);
  if (course && course.status !== 'HIDDEN') {
    await client.call(admin, 'PATCH', `/admin/courses/${course.id}/visibility`,
      { visibility: 'HIDDEN', reason: SPAM.hideReason });
    stats.actions++;
    log(`  course ${SPAM_COURSE.title}: hidden by the administrator`);
  }

  const user = existing ?? await findUser(client, admin, SPAMMER.username);
  await client.call(admin, 'PATCH', `/admin/users/${user.id}/status`, { status: 'LOCKED', reason: SPAM.lockReason });
  stats.actions++;
  log(`  ${SPAMMER.username}: locked by the administrator`);
}

/**
 * Discussions and open reports always; the spam moderation story only when an administrator is signed in.
 * Returns counts of comments, reports and administrator actions made by this run.
 */
export async function ensureModeration(client, { admin, sessions, courseIds, categoryIds, password, log }) {
  const stats = { comments: 0, reports: 0, actions: 0 };
  await ensureDiscussions(client, sessions, courseIds, stats, log);
  if (!admin) {
    log('  spam moderation skipped: set ADMIN_USERNAME and ADMIN_PASSWORD to seed it');
    return stats;
  }
  await ensureSpamModeration(client, admin, sessions, courseIds, categoryIds, password, stats, log);
  return stats;
}

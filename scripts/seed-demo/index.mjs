#!/usr/bin/env node
// Seeds the full sample catalogue through the public HTTP API only. Usage: node scripts/seed-demo/index.mjs [--dry-run]
import { existsSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { ensureAccounts, resolvePassword, writeAccountsFile } from './accounts.mjs';
import { createClient } from './api.mjs';
import { ensureCategories, ensureCourses } from './catalog.mjs';
import { CATEGORIES, COURSES, ENROLMENTS, INSTRUCTORS, LEARNERS, lessonCount } from './data.mjs';
import { ensureLearning } from './learning.mjs';
import { OPEN_REPORTS, SPAMMER, THREADS, ensureModeration } from './moderation.mjs';

const ACCOUNTS_FILE = fileURLToPath(new URL('.seed-accounts.local', import.meta.url));
const log = (line) => console.log(line);

function printPlan() {
  log('Dry run: no request is sent. The script would ensure:');
  log(`  ${CATEGORIES.length} categories: ${CATEGORIES.map((c) => c.title).join(', ')}`);
  log(`  ${INSTRUCTORS.length + LEARNERS.length} accounts: ${[...INSTRUCTORS, ...LEARNERS].map((a) => a.username).join(', ')}`);
  for (const c of COURSES) {
    log(`  course ${c.title} (${c.level}, ${c.category}, by ${c.owner}): ${c.sections.length} chapters, `
      + `${lessonCount(c)} lessons, ${c.publish ? 'PUBLISHED' : 'stays DRAFT'}`);
  }
  for (const e of ENROLMENTS) log(`  ${e.learner} enrols in ${e.course}, completes ${e.lessons} lessons`);
  const comments = THREADS.reduce((n, t) => n + 1 + (t.replies?.length ?? 0), 0);
  log(`  ${comments} discussion comments in ${THREADS.length} threads, ${OPEN_REPORTS.length} open reports`);
  log(`  with ADMIN_*: ${SPAMMER.username} posts spam and a course; the admin removes the comment, hides the course, locks the account`);
}

function printSummary(s) {
  const row = (label, made, had) => log(`  ${label.padEnd(22)}${String(made).padStart(4)} new  ${String(had).padStart(4)} already there`);
  log('\nSummary');
  row('categories', s.categories.created, CATEGORIES.length - s.categories.created);
  row('accounts', s.accounts, INSTRUCTORS.length + LEARNERS.length - s.accounts);
  row('courses', s.courses.created, s.courses.existing);
  log(`  ${'lessons written'.padEnd(22)}${String(s.courses.lessons).padStart(4)}`);
  log(`  ${'courses published'.padEnd(22)}${String(s.courses.published).padStart(4)}`);
  row('enrolments', s.learning.enrolled, s.learning.existing);
  log(`  ${'lessons completed'.padEnd(22)}${String(s.learning.completed).padStart(4)}`);
  log(`  ${'comments posted'.padEnd(22)}${String(s.moderation.comments).padStart(4)}`);
  log(`  ${'reports opened'.padEnd(22)}${String(s.moderation.reports).padStart(4)}`);
  log(`  ${'admin actions'.padEnd(22)}${String(s.moderation.actions).padStart(4)}`);
  log(`\nDemo usernames: ${[...INSTRUCTORS, ...LEARNERS].map((a) => a.username).join(', ')}`);
  log(`Passwords and e-mails are in: ${ACCOUNTS_FILE}`);
}

async function main() {
  if (process.argv.includes('--dry-run')) return printPlan();
  const baseUrl = (process.env.API_BASE_URL || 'http://localhost:8080/api/v1').replace(/\/+$/, '');
  const client = createClient({ baseUrl, log });
  const { ADMIN_USERNAME, ADMIN_PASSWORD } = process.env;
  const admin = ADMIN_USERNAME && ADMIN_PASSWORD ? client.newSession(ADMIN_USERNAME, ADMIN_PASSWORD) : null;
  log(`Seeding demo data into ${baseUrl}`);

  // Categories first: it fails fast when the admin variables are needed but missing, before anything is created.
  log('Categories');
  const categories = await ensureCategories(client, CATEGORIES, admin, log);

  log('Accounts');
  const everyone = [...INSTRUCTORS, ...LEARNERS];
  const password = resolvePassword(ACCOUNTS_FILE);
  // A new file is written before registering so a crash cannot lose the password of accounts just created.
  // An existing file is only replaced after every login worked, so a wrong SEED_PASSWORD cannot overwrite it.
  if (!existsSync(ACCOUNTS_FILE)) writeAccountsFile(ACCOUNTS_FILE, everyone, password);
  const { sessions, created } = await ensureAccounts(client, everyone, password, log);
  writeAccountsFile(ACCOUNTS_FILE, everyone, password);

  log('Courses');
  const courses = await ensureCourses(client, COURSES, categories.ids, sessions, log);

  log('Learning');
  const learning = await ensureLearning(client, ENROLMENTS, courses.ids, sessions, log);

  log('Discussions and moderation');
  const moderation = await ensureModeration(client,
    { admin, sessions, courseIds: courses.ids, categoryIds: categories.ids, password, log });

  printSummary({ categories, accounts: created, courses: courses.stats, learning, moderation });
}

main().catch((err) => {
  // err.message carries route, status and code only; request bodies and tokens are never part of it.
  console.error(`\nSeed failed: ${err.message}`);
  process.exitCode = 1;
});

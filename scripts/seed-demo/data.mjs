// Demo content and the fixed identifiers used to recognise it on a re-run. Course bodies live in
// courses-*.mjs; this file only wires them together with accounts, categories and learner progress.
import { dataCourses } from './courses-data.mjs';
import { otherCourses } from './courses-other.mjs';
import { programmingCourses } from './courses-programming.mjs';

// Demo records are found again by these prefixes, never by id, so the script works on any database.
export const DEMO_PREFIX = '[Demo]';

export const CATEGORIES = [
  { key: 'Programming', title: '[Demo] Programming', description: 'Web, software and scripting courses.' },
  { key: 'Data', title: '[Demo] Data', description: 'Data analysis, statistics and machine learning.' },
  { key: 'Design', title: '[Demo] Design', description: 'Interface, visual and product design.' },
  { key: 'Languages', title: '[Demo] Languages', description: 'Language learning for study and work.' },
];

// Emails use the reserved example.com domain, so no real mailbox can ever receive anything.
const account = (username, displayName) => ({ username, displayName, email: `${username}@example.com` });

export const INSTRUCTORS = [account('demo_instructor1', 'Demo Instructor One'), account('demo_instructor2', 'Demo Instructor Two')];
export const LEARNERS = [
  account('demo_learner1', 'Demo Learner One'),
  account('demo_learner2', 'Demo Learner Two'),
  account('demo_learner3', 'Demo Learner Three'),
];

export const COURSES = [...programmingCourses, ...otherCourses, ...dataCourses];

// `lessons` is how many lessons, counted in course order, the learner has completed. Lessons unlock
// sequentially on the backend, so "first N" is the only progress that can exist. 'all' means 100%.
// `next` marks the following lesson as started (a saved position) so "Continue" has somewhere to resume.
export const ENROLMENTS = [
  { learner: 'demo_learner1', course: '[Demo] Web Development Basics', lessons: 'all' },
  { learner: 'demo_learner1', course: '[Demo] Advanced TypeScript Patterns', lessons: 3, next: true },
  { learner: 'demo_learner1', course: '[Demo] UI Design Fundamentals', lessons: 2 },
  { learner: 'demo_learner2', course: '[Demo] Web Development Basics', lessons: 4, next: true },
  { learner: 'demo_learner2', course: '[Demo] Python for Data Analysis', lessons: 2 },
  { learner: 'demo_learner2', course: '[Demo] English for Professional Communication', lessons: 0 },
  { learner: 'demo_learner3', course: '[Demo] Python for Data Analysis', lessons: 5, next: true },
  { learner: 'demo_learner3', course: '[Demo] English for Professional Communication', lessons: 1 },
];

export const lessonCount = (course) => course.sections.reduce((n, s) => n + s.lessons.length, 0);

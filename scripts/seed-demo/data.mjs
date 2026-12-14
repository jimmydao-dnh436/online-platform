// Demo content and the fixed identifiers used to recognise it on a re-run. Course bodies live in
// courses-*.mjs; this file only wires them together with accounts, categories and learner progress.
import { dataCourses } from './courses-data.mjs';
import { moreCourses } from './courses-more.mjs';
import { otherCourses } from './courses-other.mjs';
import { programmingCourses } from './courses-programming.mjs';

// Demo records are found again by these prefixes, never by id, so the script works on any database.
export const DEMO_PREFIX = '[Demo]';

export const CATEGORIES = [
  { key: 'Programming', title: '[Demo] Programming', description: 'Web, software and scripting courses.' },
  { key: 'Data', title: '[Demo] Data', description: 'Data analysis, statistics and machine learning.' },
  { key: 'Design', title: '[Demo] Design', description: 'Interface, visual and product design.' },
  { key: 'Languages', title: '[Demo] Languages', description: 'Language learning for study and work.' },
  { key: 'Business', title: '[Demo] Business', description: 'Management, productivity and personal finance.' },
  { key: 'Mathematics', title: '[Demo] Mathematics', description: 'Statistics, logic and problem solving.' },
];

// Emails use the reserved example.com domain, so no real mailbox can ever receive anything.
const account = (username, displayName) => ({ username, displayName, email: `${username}@example.com` });

export const INSTRUCTORS = [
  account('demo_instructor1', 'Demo Instructor One'),
  account('demo_instructor2', 'Demo Instructor Two'),
  account('demo_instructor3', 'Demo Instructor Three'),
];
export const LEARNERS = [
  account('demo_learner1', 'Demo Learner One'),
  account('demo_learner2', 'Demo Learner Two'),
  account('demo_learner3', 'Demo Learner Three'),
  account('demo_learner4', 'Demo Learner Four'),
  account('demo_learner5', 'Demo Learner Five'),
  account('demo_learner6', 'Demo Learner Six'),
  account('demo_learner7', 'Demo Learner Seven'),
  account('demo_learner8', 'Demo Learner Eight'),
  account('demo_learner9', 'Demo Learner Nine'),
  account('demo_learner10', 'Demo Learner Ten'),
  account('demo_learner11', 'Demo Learner Eleven'),
  account('demo_learner12', 'Demo Learner Twelve'),
  account('demo_learner13', 'Demo Learner Thirteen'),
  account('demo_learner14', 'Demo Learner Fourteen'),
  account('demo_learner15', 'Demo Learner Fifteen'),
];

export const COURSES = [...programmingCourses, ...otherCourses, ...dataCourses, ...moreCourses];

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
  // Learners 4-15 and the courses of courses-more.mjs: a mix of finished, in-progress and untouched enrolments,
  // with several learners per course so the instructor's "Learners" tab and the admin dashboard have data.
  { learner: 'demo_learner1', course: '[Demo] Java Programming from Zero', lessons: 3, next: true },
  { learner: 'demo_learner2', course: '[Demo] Statistics for Everyday Decisions', lessons: 2 },
  { learner: 'demo_learner3', course: '[Demo] IELTS Writing Task 2 Strategies', lessons: 'all' },
  { learner: 'demo_learner4', course: '[Demo] Java Programming from Zero', lessons: 'all' },
  { learner: 'demo_learner4', course: '[Demo] Git and GitHub for Teams', lessons: 3, next: true },
  { learner: 'demo_learner4', course: '[Demo] SQL for Beginners', lessons: 2 },
  { learner: 'demo_learner5', course: '[Demo] Java Programming from Zero', lessons: 4, next: true },
  { learner: 'demo_learner5', course: '[Demo] REST API Design with Spring Boot', lessons: 1 },
  { learner: 'demo_learner5', course: '[Demo] Personal Finance Basics', lessons: 'all' },
  { learner: 'demo_learner6', course: '[Demo] Git and GitHub for Teams', lessons: 'all' },
  { learner: 'demo_learner6', course: '[Demo] Project Management Fundamentals', lessons: 2, next: true },
  { learner: 'demo_learner6', course: '[Demo] Statistics for Everyday Decisions', lessons: 3 },
  { learner: 'demo_learner7', course: '[Demo] SQL for Beginners', lessons: 'all' },
  { learner: 'demo_learner7', course: '[Demo] Data Visualisation Essentials', lessons: 2, next: true },
  { learner: 'demo_learner7', course: '[Demo] Statistics for Everyday Decisions', lessons: 1 },
  { learner: 'demo_learner8', course: '[Demo] IELTS Writing Task 2 Strategies', lessons: 3, next: true },
  { learner: 'demo_learner8', course: '[Demo] English for Professional Communication', lessons: 2 },
  { learner: 'demo_learner8', course: '[Demo] Japanese for Beginners: Hiragana and Katakana', lessons: 'all' },
  { learner: 'demo_learner9', course: '[Demo] Japanese for Beginners: Hiragana and Katakana', lessons: 2, next: true },
  { learner: 'demo_learner9', course: '[Demo] UI Design Fundamentals', lessons: 1 },
  { learner: 'demo_learner9', course: '[Demo] Mobile App Prototyping', lessons: 3 },
  { learner: 'demo_learner10', course: '[Demo] Personal Finance Basics', lessons: 2 },
  { learner: 'demo_learner10', course: '[Demo] Project Management Fundamentals', lessons: 'all' },
  { learner: 'demo_learner10', course: '[Demo] Java Programming from Zero', lessons: 1 },
  { learner: 'demo_learner11', course: '[Demo] Web Development Basics', lessons: 'all' },
  { learner: 'demo_learner11', course: '[Demo] Java Programming from Zero', lessons: 2, next: true },
  { learner: 'demo_learner11', course: '[Demo] Git and GitHub for Teams', lessons: 1 },
  { learner: 'demo_learner12', course: '[Demo] Mobile App Prototyping', lessons: 'all' },
  { learner: 'demo_learner12', course: '[Demo] UI Design Fundamentals', lessons: 3, next: true },
  { learner: 'demo_learner13', course: '[Demo] Statistics for Everyday Decisions', lessons: 'all' },
  { learner: 'demo_learner13', course: '[Demo] Python for Data Analysis', lessons: 3, next: true },
  { learner: 'demo_learner13', course: '[Demo] SQL for Beginners', lessons: 4 },
  { learner: 'demo_learner14', course: '[Demo] Java Programming from Zero', lessons: 0 },
  { learner: 'demo_learner14', course: '[Demo] IELTS Writing Task 2 Strategies', lessons: 1 },
  { learner: 'demo_learner14', course: '[Demo] Personal Finance Basics', lessons: 3, next: true },
  { learner: 'demo_learner15', course: '[Demo] REST API Design with Spring Boot', lessons: 2, next: true },
  { learner: 'demo_learner15', course: '[Demo] Git and GitHub for Teams', lessons: 2 },
  { learner: 'demo_learner15', course: '[Demo] Advanced TypeScript Patterns', lessons: 1 },
];

export const lessonCount = (course) => course.sections.reduce((n, s) => n + s.lessons.length, 0);

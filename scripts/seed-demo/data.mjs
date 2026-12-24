// Demo content and the fixed identifiers used to recognise it on a re-run. Course bodies live in
// courses-*.mjs; this file only wires them together with accounts, categories and learner progress.
import { dataCourses } from './courses-data.mjs';
import { moreCourses } from './courses-more.mjs';
import { OCW_OWNER, ocwCourses } from './courses-ocw.mjs';
import { otherCourses } from './courses-other.mjs';
import { programmingCourses } from './courses-programming.mjs';

// Records are found again by title and username, never by id, so the script works on any database.
export const CATEGORIES = [
  { key: 'Programming', title: 'Programming', description: 'Web, software and scripting courses.' },
  { key: 'Data', title: 'Data', description: 'Data analysis, statistics and machine learning.' },
  { key: 'Design', title: 'Design', description: 'Interface, visual and product design.' },
  { key: 'Languages', title: 'Languages', description: 'Language learning for study and work.' },
  { key: 'Business', title: 'Business', description: 'Management, productivity and personal finance.' },
  { key: 'Mathematics', title: 'Mathematics', description: 'Statistics, logic and problem solving.' },
];

// Emails use the reserved example.com domain, so no real mailbox can ever receive anything.
const account = (username, displayName) => ({ username, displayName, email: `${username}@example.com` });

export const INSTRUCTORS = [
  account('demo_instructor1', 'Minh Tran'),
  account('demo_instructor2', 'Laura Bennett'),
  account('demo_instructor3', 'Daniel Okafor'),
  account(OCW_OWNER, 'Open Course Library'),
];
export const LEARNERS = [
  account('demo_learner1', 'An Le'),
  account('demo_learner2', 'Sofia Martins'),
  account('demo_learner3', 'Khoa Pham'),
  account('demo_learner4', 'Emily Carter'),
  account('demo_learner5', 'Huy Vo'),
  account('demo_learner6', 'Priya Nair'),
  account('demo_learner7', 'Linh Dang'),
  account('demo_learner8', 'Marco Rossi'),
  account('demo_learner9', 'Yuki Tanaka'),
  account('demo_learner10', 'Thao Bui'),
  account('demo_learner11', 'Noah Fischer'),
  account('demo_learner12', 'Mai Hoang'),
  account('demo_learner13', 'Lucas Silva'),
  account('demo_learner14', 'Quang Do'),
  account('demo_learner15', 'Hannah Kim'),
];

export const COURSES = [...programmingCourses, ...otherCourses, ...dataCourses, ...moreCourses, ...ocwCourses];

// `lessons` is how many lessons, counted in course order, the learner has completed. Lessons unlock
// sequentially on the backend, so "first N" is the only progress that can exist. 'all' means 100%.
// `next` marks the following lesson as started (a saved position) so "Continue" has somewhere to resume.
export const ENROLMENTS = [
  { learner: 'demo_learner1', course: 'Web Development Basics', lessons: 'all' },
  { learner: 'demo_learner1', course: 'Advanced TypeScript Patterns', lessons: 3, next: true },
  { learner: 'demo_learner1', course: 'UI Design Fundamentals', lessons: 2 },
  { learner: 'demo_learner2', course: 'Web Development Basics', lessons: 4, next: true },
  { learner: 'demo_learner2', course: 'Python for Data Analysis', lessons: 2 },
  { learner: 'demo_learner2', course: 'English for Professional Communication', lessons: 0 },
  { learner: 'demo_learner3', course: 'Python for Data Analysis', lessons: 5, next: true },
  { learner: 'demo_learner3', course: 'English for Professional Communication', lessons: 1 },
  // Learners 4-15 and the courses of courses-more.mjs: a mix of finished, in-progress and untouched enrolments,
  // with several learners per course so the instructor's "Learners" tab and the admin dashboard have data.
  { learner: 'demo_learner1', course: 'Java Programming from Zero', lessons: 3, next: true },
  { learner: 'demo_learner2', course: 'Statistics for Everyday Decisions', lessons: 2 },
  { learner: 'demo_learner3', course: 'IELTS Writing Task 2 Strategies', lessons: 'all' },
  { learner: 'demo_learner4', course: 'Java Programming from Zero', lessons: 'all' },
  { learner: 'demo_learner4', course: 'Git and GitHub for Teams', lessons: 3, next: true },
  { learner: 'demo_learner4', course: 'SQL for Beginners', lessons: 2 },
  { learner: 'demo_learner5', course: 'Java Programming from Zero', lessons: 4, next: true },
  { learner: 'demo_learner5', course: 'REST API Design with Spring Boot', lessons: 1 },
  { learner: 'demo_learner5', course: 'Personal Finance Basics', lessons: 'all' },
  { learner: 'demo_learner6', course: 'Git and GitHub for Teams', lessons: 'all' },
  { learner: 'demo_learner6', course: 'Project Management Fundamentals', lessons: 2, next: true },
  { learner: 'demo_learner6', course: 'Statistics for Everyday Decisions', lessons: 3 },
  { learner: 'demo_learner7', course: 'SQL for Beginners', lessons: 'all' },
  { learner: 'demo_learner7', course: 'Data Visualisation Essentials', lessons: 2, next: true },
  { learner: 'demo_learner7', course: 'Statistics for Everyday Decisions', lessons: 1 },
  { learner: 'demo_learner8', course: 'IELTS Writing Task 2 Strategies', lessons: 3, next: true },
  { learner: 'demo_learner8', course: 'English for Professional Communication', lessons: 2 },
  { learner: 'demo_learner8', course: 'Japanese for Beginners: Hiragana and Katakana', lessons: 'all' },
  { learner: 'demo_learner9', course: 'Japanese for Beginners: Hiragana and Katakana', lessons: 2, next: true },
  { learner: 'demo_learner9', course: 'UI Design Fundamentals', lessons: 1 },
  { learner: 'demo_learner9', course: 'Mobile App Prototyping', lessons: 3 },
  { learner: 'demo_learner10', course: 'Personal Finance Basics', lessons: 2 },
  { learner: 'demo_learner10', course: 'Project Management Fundamentals', lessons: 'all' },
  { learner: 'demo_learner10', course: 'Java Programming from Zero', lessons: 1 },
  { learner: 'demo_learner11', course: 'Web Development Basics', lessons: 'all' },
  { learner: 'demo_learner11', course: 'Java Programming from Zero', lessons: 2, next: true },
  { learner: 'demo_learner11', course: 'Git and GitHub for Teams', lessons: 1 },
  { learner: 'demo_learner12', course: 'Mobile App Prototyping', lessons: 'all' },
  { learner: 'demo_learner12', course: 'UI Design Fundamentals', lessons: 3, next: true },
  { learner: 'demo_learner13', course: 'Statistics for Everyday Decisions', lessons: 'all' },
  { learner: 'demo_learner13', course: 'Python for Data Analysis', lessons: 3, next: true },
  { learner: 'demo_learner13', course: 'SQL for Beginners', lessons: 4 },
  { learner: 'demo_learner14', course: 'Java Programming from Zero', lessons: 0 },
  { learner: 'demo_learner14', course: 'IELTS Writing Task 2 Strategies', lessons: 1 },
  { learner: 'demo_learner14', course: 'Personal Finance Basics', lessons: 3, next: true },
  { learner: 'demo_learner15', course: 'REST API Design with Spring Boot', lessons: 2, next: true },
  { learner: 'demo_learner15', course: 'Git and GitHub for Teams', lessons: 2 },
  { learner: 'demo_learner15', course: 'Advanced TypeScript Patterns', lessons: 1 },
  // Courses with real lectures (courses-ocw.mjs).
  { learner: 'demo_learner1', course: 'Introduction to Computer Science and Programming in Python', lessons: 3, next: true },
  { learner: 'demo_learner2', course: 'Introduction to Computational Thinking and Data Science', lessons: 2, next: true },
  { learner: 'demo_learner3', course: 'Linear Algebra', lessons: 4, next: true },
  { learner: 'demo_learner4', course: 'Introduction to Algorithms', lessons: 5, next: true },
  { learner: 'demo_learner5', course: 'Introduction to Computer Science and Programming in Python', lessons: 'all' },
  { learner: 'demo_learner8', course: 'Artificial Intelligence', lessons: 1, next: true },
  { learner: 'demo_learner10', course: 'Finance Theory I', lessons: 2, next: true },
  { learner: 'demo_learner13', course: 'Linear Algebra', lessons: 1 },
  { learner: 'demo_learner15', course: 'Computer Systems Security', lessons: 3, next: true },
  { learner: 'demo_learner14', course: 'Mathematics for Computer Science', lessons: 2 },
];

export const lessonCount = (course) => course.sections.reduce((n, s) => n + s.lessons.length, 0);

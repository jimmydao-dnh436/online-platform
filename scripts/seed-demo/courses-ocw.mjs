// Catalogue courses built from real MIT OpenCourseWare lectures (ocw-courses.json, refreshed by fetch-ocw.mjs).
// The owner is a neutral library account: the lecturers are credited in the description, never given an account.
import { readFileSync } from 'node:fs';
import { doc } from './lesson-kit.mjs';

const { licence, courses } = JSON.parse(readFileSync(new URL('ocw-courses.json', import.meta.url), 'utf8'));

export const OCW_OWNER = 'open_course_library';

/** The licence asks for the authors, the source, the licence and a note about changes. */
const credit = ({ lecturers, source }) =>
  `Lectures by ${lecturers.join(', ')}. Source: MIT OpenCourseWare ${source.number}, ${source.term} (${source.url}), `
  + `licensed under CC BY-NC-SA 4.0 (${licence}). This is a selection of the original lectures, grouped into new chapters.`;

export const ocwCourses = courses.map((course) => ({
  title: course.title,
  subtitle: course.subtitle,
  description: `${course.description}\n\n${credit(course)}`,
  requirements: course.requirements,
  level: course.level,
  category: course.category,
  owner: OCW_OWNER,
  publish: true,
  thumbnailUrl: course.thumbnailUrl,
  sections: course.chapters.map((chapter, index) => ({
    title: chapter.title,
    description: chapter.description,
    lessons: [
      ...chapter.lessons.map((lesson) => ({
        contentType: 'VIDEO', title: lesson.title, description: lesson.description,
        contentUrl: lesson.videoUrl, durationSeconds: lesson.durationSeconds,
      })),
      // The last chapter ends with the way to the notes and assignments that are not copied here.
      ...(index === course.chapters.length - 1
        ? [doc('Notes, readings and assignments', 'The complete course materials on MIT OpenCourseWare.', course.source.url)]
        : []),
    ],
  })),
}));

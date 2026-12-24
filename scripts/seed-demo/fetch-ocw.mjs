#!/usr/bin/env node
// Refreshes ocw-courses.json from MIT OpenCourseWare. Run it only when ocw-selection.mjs changes: the seed reads
// the committed JSON, so loading sample data never depends on these sites.
//   ocw.mit.edu       the data.json of a course and of each of its resources (no key; allowed by robots.txt)
//   archive.org       the exact length of every video, which the platform needs to measure progress
// Only text and links are stored; no picture or video is copied. Everything selected must carry the
// CC BY-NC-SA 4.0 licence, otherwise the script stops.
import { writeFileSync } from 'node:fs';
import { SELECTION } from './ocw-selection.mjs';

const OCW = 'https://ocw.mit.edu';
const LICENCE = 'https://creativecommons.org/licenses/by-nc-sa/4.0/';
const OUTPUT = new URL('ocw-courses.json', import.meta.url);
const PARALLEL = 6;

async function getJson(url) {
  const res = await fetch(url, { signal: AbortSignal.timeout(30_000) });
  if (!res.ok) throw new Error(`${url} -> ${res.status}`);
  return res.json();
}

/** Runs `task` over the items with a small, fixed number of requests in flight. */
async function mapLimited(items, task) {
  const out = new Array(items.length);
  let next = 0;
  await Promise.all(Array.from({ length: PARALLEL }, async () => {
    while (next < items.length) {
      const i = next++;
      out[i] = await task(items[i]);
    }
  }));
  return out;
}

const ENTITIES = { amp: '&', lt: '<', gt: '>', quot: '"', nbsp: ' ', rsquo: '’', lsquo: '‘', ldquo: '“', rdquo: '”', ndash: '–', mdash: '—', hellip: '…' };

/** OCW fields hold HTML; the platform shows plain text. */
const plain = (html) => (html ?? '')
  .replace(/<\/p>|<br\s*\/?>/gi, '\n').replace(/<[^>]+>/g, '')
  .replace(/&#(\d+);/g, (_, code) => String.fromCodePoint(Number(code)))
  .replace(/&#x([0-9a-f]+);/gi, (_, code) => String.fromCodePoint(Number.parseInt(code, 16)))
  .replace(/&(\w+);/g, (whole, name) => ENTITIES[name] ?? whole)
  .replace(/[ \t]+/g, ' ').replace(/\s*\n\s*/g, '\n').trim();

/** Keeps the summary of a lecture and drops the "Instructor: ..." line, which the course credit already covers. */
const lectureSummary = (html) => plain(html).split('\n')
  .filter((line) => !/^(Instructors?|Lecturers?|Speakers?):/i.test(line))
  .join(' ').replace(/^Description:\s*/i, '').trim();

function requireLicence(licence, what) {
  if (licence !== LICENCE) throw new Error(`${what} is not CC BY-NC-SA 4.0 (${licence}); choose something else`);
}

async function fetchCourse(choice) {
  const base = `${OCW}/courses/${choice.slug}`;
  const course = await getJson(`${base}/data.json`);
  requireLicence(course.content_licenses?.[0] ?? course.license, choice.slug);

  const map = await getJson(`${base}/content_map.json`);
  const resources = await mapLimited(
    Object.values(map).filter((path) => path.includes('/resources/') && path.endsWith('/data.json')),
    // A single broken resource does not matter unless a selected lecture is missing, which is checked below.
    (path) => getJson(OCW + path).catch(() => null));
  const videos = new Map();
  for (const item of resources) {
    const url = item?.resourcetype === 'Video' && item.video_files?.archive_url;
    const file = url && url.split('/').pop();
    if (file && !videos.has(file)) videos.set(file, { ...item, url: url.replace(/^http:/, 'https:') });
  }

  const lengths = new Map(); // archive.org item -> Map(file -> seconds)
  const secondsOf = async (url, file) => {
    const item = url.split('/download/')[1].split('/')[0];
    if (!lengths.has(item)) {
      const { result } = await getJson(`https://archive.org/metadata/${item}/files`);
      lengths.set(item, new Map(result.filter((f) => f.length).map((f) => [f.name, Number(f.length)])));
    }
    const seconds = Math.floor(lengths.get(item).get(file) ?? 0);
    if (!(seconds > 0)) throw new Error(`No length for ${item}/${file}`);
    return seconds;
  };

  const chapters = [];
  for (const [title, description, lectures] of choice.chapters) {
    const lessons = [];
    for (const { file, title: ownTitle } of lectures) {
      const video = videos.get(file);
      if (!video) throw new Error(`${choice.slug}: no lecture uses ${file}`);
      requireLicence(video.license, file);
      lessons.push({
        title: ownTitle ?? plain(video.title).replace(/^Lecture \w+: /, ''),
        description: lectureSummary(video.content) || null,
        videoUrl: video.url,
        durationSeconds: await secondsOf(video.url, file),
      });
    }
    chapters.push({ title, description, lessons });
  }

  const image = course.course_image_metadata;
  // A picture may belong to somebody else; without the course licence the platform draws its own placeholder.
  const imageOk = image?.license === LICENCE && image.file;
  console.log(`${course.course_title.trim()}: ${chapters.flatMap((c) => c.lessons).length} lectures${imageOk ? '' : ', no reusable picture'}`);
  return {
    title: course.course_title.trim(),
    subtitle: choice.subtitle,
    description: plain(course.course_description_html),
    level: choice.level,
    category: choice.category,
    requirements: choice.requirements,
    thumbnailUrl: imageOk ? OCW + image.file : null,
    lecturers: course.instructors.map((person) => person.title),
    source: { number: course.primary_course_number, term: `${course.term} ${course.year}`, url: `${base}/` },
    chapters,
  };
}

const courses = [];
for (const choice of SELECTION) courses.push(await fetchCourse(choice));
writeFileSync(OUTPUT, `${JSON.stringify({ licence: LICENCE, courses }, null, 2)}\n`);
console.log(`Wrote ${courses.length} courses.`);

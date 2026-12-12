// Catalogue content created through the public API: categories (admin) and courses (instructors).
import { lessonCount } from './data.mjs';

/**
 * Categories are matched by exact title. The public list is checked first so the admin account is only
 * needed (and logged in, which is rate limited) when something is actually missing.
 * Returns a Map key -> categoryId and the number of categories created now.
 */
export async function ensureCategories(client, categories, adminSession, log) {
  const publicList = (await client.publicCall('GET', '/categories')).data;
  const ids = new Map();
  const missing = [];
  for (const cat of categories) {
    const found = publicList.find((c) => c.title === cat.title);
    if (found) ids.set(cat.key, found.id);
    else missing.push(cat);
  }
  if (missing.length === 0) return { ids, created: 0 };
  if (!adminSession) throw new Error('Categories are missing: set ADMIN_USERNAME and ADMIN_PASSWORD to create them.');

  // The admin list also shows PRIVATE categories, so a hidden demo category is restored, not duplicated.
  const all = (await client.call(adminSession, 'GET', '/admin/categories?size=50')).data.content;
  let created = 0;
  for (const cat of missing) {
    const existing = all.find((c) => c.title === cat.title);
    if (existing) {
      await client.call(adminSession, 'PATCH', `/categories/${existing.id}/visibility`, { visibility: 'PUBLIC' });
      ids.set(cat.key, existing.id);
      log(`  category ${cat.title}: made PUBLIC again`);
      continue;
    }
    const body = { title: cat.title, description: cat.description, status: 'PUBLIC' };
    const made = (await client.call(adminSession, 'POST', '/categories/add', body)).data;
    ids.set(cat.key, made.id);
    created++;
    log(`  category ${cat.title}: created`);
  }
  return { ids, created };
}

/** All courses of the signed-in instructor, keyed by title (the instructor list has no title lookup). */
async function listOwnCourses(client, session) {
  const byTitle = new Map();
  for (let page = 0; ; page++) {
    const { content, page: meta } = (await client.call(session, 'GET', `/instructor/courses?size=50&page=${page}`)).data;
    content.forEach((c) => byTitle.set(c.title, c));
    if (page + 1 >= meta.totalPages) return byTitle;
  }
}

async function createContent(client, session, courseId, def) {
  for (const sec of def.sections) {
    const made = (await client.call(session, 'POST', `/instructor/courses/${courseId}/sections`,
      { title: sec.title, description: sec.description })).data;
    // Lessons are created one by one so their positions follow the order in the definition.
    for (const lesson of sec.lessons) {
      await client.call(session, 'POST', `/instructor/courses/${courseId}/sections/${made.id}/lessons`, lesson);
    }
  }
}

/** Publishes with the version the server just returned; one retry covers a concurrent edit. */
async function publish(client, session, courseId) {
  for (let attempt = 0; attempt < 2; attempt++) {
    const { version } = (await client.call(session, 'GET', `/instructor/courses/${courseId}`)).data;
    const out = await client.call(session, 'PATCH', `/instructor/courses/${courseId}/visibility`,
      { visibility: 'PUBLISHED', expectedVersion: version }, [409]);
    if (out.status !== 409) return;
    if (out.data?.code !== 'COURSE_VERSION_CONFLICT') throw new Error(`Publish refused: ${out.data?.code}`);
  }
  throw new Error('Publish kept hitting COURSE_VERSION_CONFLICT');
}

/**
 * Creates every missing course with its content, then publishes those marked `publish`.
 * Content is only written while a course is a DRAFT: the backend freezes it once published (CONTENT_LOCKED),
 * so a published course found on a re-run is already complete and is left untouched.
 */
export async function ensureCourses(client, courses, categoryIds, sessions, log) {
  const stats = { created: 0, existing: 0, lessons: 0, published: 0 };
  const ids = new Map();
  const owned = new Map();
  for (const def of courses) {
    const session = sessions.get(def.owner);
    if (!owned.has(def.owner)) owned.set(def.owner, await listOwnCourses(client, session));
    let course = owned.get(def.owner).get(def.title);
    const existed = Boolean(course);
    if (existed) {
      stats.existing++;
    } else {
      // Explicit field list: the definition also carries seed-only keys (owner, publish, sections).
      const { title, subtitle, description, level, requirements, thumbnailUrl } = def;
      const body = { title, subtitle, description, level, requirements, thumbnailUrl, categoryId: categoryIds.get(def.category) };
      course = (await client.call(session, 'POST', '/instructor/courses', body)).data;
      stats.created++;
    }
    let status = course.status;
    const sections = (await client.call(session, 'GET', `/instructor/courses/${course.id}/sections`)).data;
    if (status === 'DRAFT' && sections.length === 0) {
      await createContent(client, session, course.id, def);
      stats.lessons += lessonCount(def);
    } else if (status === 'DRAFT' && sections.flatMap((s) => s.lessons).length !== lessonCount(def)) {
      log(`  WARNING ${def.title}: draft content differs from the definition; delete the course to reseed it`);
    }
    if (def.publish && status === 'DRAFT') {
      await publish(client, session, course.id);
      stats.published++;
      status = 'PUBLISHED';
    }
    ids.set(def.title, course.id);
    log(`  course ${def.title}: ${existed ? 'existing' : 'created'}, ${status}`);
  }
  return { ids, stats };
}

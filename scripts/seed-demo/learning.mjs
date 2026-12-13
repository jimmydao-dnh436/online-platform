// Learner activity through the public learning API: enrolment, lesson completion and saved positions.

/** Lessons of an outline flattened in course order, which is also the order they unlock in. */
const flattenOutline = (outline) => outline.chapters.flatMap((chapter) => chapter.lessons);

/**
 * Enrols every learner as planned and completes the first N lessons of each course.
 * Safe to repeat: an existing enrolment answers 409 ALREADY_ENROLLED and completed lessons are skipped,
 * so a second run changes nothing.
 */
export async function ensureLearning(client, plan, courseIds, sessions, log) {
  const stats = { enrolled: 0, existing: 0, completed: 0 };
  for (const item of plan) {
    const session = sessions.get(item.learner);
    const courseId = courseIds.get(item.course);
    const base = `/learning/courses/${courseId}`;

    const enrol = await client.call(session, 'POST', `${base}/enrolment`, undefined, [409]);
    if (enrol.status === 201) stats.enrolled++;
    else if (enrol.status === 409 && enrol.data?.code === 'ALREADY_ENROLLED') stats.existing++;
    else if (enrol.status !== 200) throw new Error(`Unexpected enrolment answer ${enrol.status} ${enrol.data?.code ?? ''}`);

    const lessons = flattenOutline((await client.call(session, 'GET', `${base}/outline`)).data);
    const target = item.lessons === 'all' ? lessons.length : item.lessons;
    for (const lesson of lessons.slice(0, target)) {
      if (lesson.state === 'COMPLETED') continue;
      // A video can only be completed after the watched position reaches the threshold (90% of the duration).
      if (lesson.type === 'VIDEO') {
        await client.call(session, 'PUT', `${base}/lessons/${lesson.lessonId}/position`, { positionSeconds: lesson.durationSeconds });
      }
      await client.call(session, 'POST', `${base}/lessons/${lesson.lessonId}/complete`);
      stats.completed++;
    }

    // Leave the following lesson half-way so the "Continue" button of My learning has a position to resume.
    // The outline was read before the loop, so the next lesson may still show LOCKED; it is open by now.
    const next = lessons[target];
    if (item.next && next && (next.state === 'NOT_STARTED' || next.state === 'LOCKED')) {
      const half = next.type === 'VIDEO' ? { positionSeconds: Math.floor(next.durationSeconds / 2) } : { positionPercent: 40 };
      await client.call(session, 'PUT', `${base}/lessons/${next.lessonId}/position`, half);
    }
    log(`  ${item.learner} -> ${item.course}: ${Math.min(target, lessons.length)}/${lessons.length} lessons completed`);
  }
  return stats;
}

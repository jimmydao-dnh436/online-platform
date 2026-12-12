package com.project.online_platform.course;

import java.util.UUID;

/**
 * The study material of one lesson, for other modules.
 * <p>
 * Kept apart from {@link LessonRef} on purpose: {@code LessonRef} is loaded for every lesson of a course (outline,
 * progress, resume, batch lookups) and a TEXT lesson body can be up to 100 000 characters, so adding the material
 * there would put it on every one of those paths. This record is read for exactly one lesson, only when a learner
 * opens it. Both fields are {@code null} when the instructor has not added material yet.
 *
 * @param contentUrl link to the video or document; {@code null} when the lesson has none
 * @param content    inline text of a TEXT lesson (or notes of another type); {@code null} when the lesson has none
 */
public record LessonMaterial(UUID lessonId, UUID courseId, String contentUrl, String content) {
}

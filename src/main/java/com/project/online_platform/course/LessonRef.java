package com.project.online_platform.course;

import java.util.UUID;

/**
 * Read-only view of a lesson for other modules.
 *
 * @param chapterPosition order of the chapter in the course (1-based)
 * @param lessonPosition  order of the lesson in its chapter (1-based)
 * @param type            VIDEO, DOCUMENT, SLIDES or TEXT
 * @param durationSeconds video length; {@code null} for other types
 */
public record LessonRef(
        UUID lessonId,
        UUID courseId,
        UUID chapterId,
        String chapterTitle,
        int chapterPosition,
        int lessonPosition,
        String title,
        String type,
        Integer durationSeconds) {

    public boolean isVideo() {
        return "VIDEO".equals(type);
    }

    public boolean isDocument() {
        return "DOCUMENT".equals(type);
    }

    public boolean isSlides() {
        return "SLIDES".equals(type);
    }
}

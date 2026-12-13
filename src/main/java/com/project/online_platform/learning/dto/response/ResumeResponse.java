package com.project.online_platform.learning.dto.response;

import java.util.UUID;

/** Where "Continue" takes the learner (FR-LRN-07). */
public record ResumeResponse(
        UUID courseId,
        UUID lessonId,
        Integer positionSeconds,
        Integer positionPercent,
        Reason reason) {

    public enum Reason {
        /** The lesson opened most recently. */
        LAST_LESSON,
        /** Never opened a lesson: the first lesson not completed. */
        NOT_STARTED,
        /** The last lesson was removed from the course: the first lesson not completed. */
        LAST_LESSON_REMOVED,
        /** All lessons completed: the first lesson, for review. */
        COURSE_COMPLETED
    }
}

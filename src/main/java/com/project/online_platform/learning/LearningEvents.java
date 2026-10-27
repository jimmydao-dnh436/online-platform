package com.project.online_platform.learning;

import java.time.Instant;
import java.util.UUID;

/**
 * Events published by the Learning module. Other modules react with {@code @ApplicationModuleListener},
 * e.g. the Interaction module for notifications (Could) or the Assessment module.
 */
public final class LearningEvents {

    private LearningEvents() {
    }

    /** A user enrolled (or re-enrolled) in a course. */
    public record Enrolled(UUID enrolmentId, UUID userId, UUID courseId, boolean reEnrolment, Instant occurredAt) {
    }

    /** A user left a course. */
    public record LeftCourse(UUID enrolmentId, UUID userId, UUID courseId, Instant occurredAt) {
    }

    /** A lesson became completed. */
    public record LessonCompleted(UUID enrolmentId, UUID userId, UUID courseId, UUID lessonId,
            int progressPercent, Instant occurredAt) {
    }

    /** Every lesson of the course is completed. */
    public record CourseCompleted(UUID enrolmentId, UUID userId, UUID courseId, Instant occurredAt) {
    }
}

package com.project.online_platform.admin.dto;

import java.util.List;
import java.util.UUID;

/** Figures of one course for the administrator (FR-ADM-07). */
public record CourseStatisticsResponse(
        UUID courseId,
        String title,
        String visibility,
        long enrolments,
        long active,
        long completed,
        long left,
        double completionRate,
        int averageProgressPercent,
        List<LessonCompletion> lessons) {

    /** How many learners completed each lesson, in course order: shows where learners stop. */
    public record LessonCompletion(UUID lessonId, String title, int order, long completedCount) {
    }
}

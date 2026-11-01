package com.project.online_platform.admin.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** FR-ADM-07 admin dashboard. Rates are fractions from 0 to 1. */
public record DashboardResponse(Instant generatedAt, Figures figures, List<CourseFigures> courses) {

    /**
     * @param averageCompletionRate BR-ADM-03: mean completion rate of the published courses with at least one enrolment
     */
    public record Figures(long totalEnrolments, long newEnrolmentsLast30Days, long completionsLast30Days,
            long activeLearnersLast7Days, double averageCompletionRate) {
    }

    /** One course with at least one enrolment; {@code status} is the course status from the Course module. */
    public record CourseFigures(UUID courseId, String title, String status, long enrolments, long active,
            long completed, long dropped, double completionRate, int averageProgressPercent) {
    }
}

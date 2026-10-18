package com.project.online_platform.admin.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** FR-ADM-07 admin dashboard. Rates are fractions from 0 to 1. */
public record DashboardResponse(Range range, Figures figures, List<TrendPoint> trend, List<TopCourse> topCourses) {

    public record Range(LocalDate from, LocalDate to, Granularity granularity) {
    }

    /**
     * @param averageCompletionRate BR-ADM-03: mean completion rate of the published courses with at least one enrolment
     */
    public record Figures(long totalEnrolments, long newEnrolments, long completions, long activeLearnersLast7Days,
            double averageCompletionRate) {
    }

    public record TrendPoint(LocalDate periodStart, long newEnrolments, long completions) {
    }

    public record TopCourse(UUID courseId, String title, long enrolments, double completionRate) {
    }
}

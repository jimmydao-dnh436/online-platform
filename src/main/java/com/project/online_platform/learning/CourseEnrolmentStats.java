package com.project.online_platform.learning;

import java.util.UUID;

/**
 * Enrolment figures of one course.
 *
 * @param averageProgressPercent mean progress of ACTIVE and COMPLETED enrolments (0 when none)
 */
public record CourseEnrolmentStats(
        UUID courseId,
        long total,
        long active,
        long completed,
        long dropped,
        int averageProgressPercent) {

    /** BR-ADM-03: completed enrolments divided by all enrolments of the course; 0 when there is none. */
    public double completionRate() {
        return total == 0 ? 0.0 : (double) completed / total;
    }
}

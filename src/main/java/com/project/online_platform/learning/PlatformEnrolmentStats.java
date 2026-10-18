package com.project.online_platform.learning;

/**
 * Platform-wide enrolment figures (FR-ADM-07).
 *
 * @param newEnrolments           enrolments created in the requested range
 * @param completionsInRange      enrolments completed in the requested range
 * @param activeLearnersLast7Days distinct learners who opened a lesson in the 7 days before the range end
 */
public record PlatformEnrolmentStats(
        long totalEnrolments,
        long newEnrolments,
        long completionsInRange,
        long activeLearnersLast7Days) {
}

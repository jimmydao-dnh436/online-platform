package com.project.online_platform.learning;

/**
 * Platform-wide enrolment figures (FR-ADM-07), calculated at the {@code now} given to
 * {@link LearningApi#platformStats}.
 *
 * @param totalEnrolments         every enrolment ever made, whatever its status
 * @param newEnrolmentsLast30Days enrolments created in the 30 days before {@code now}
 * @param completionsLast30Days   enrolments completed in the 30 days before {@code now}
 * @param activeLearnersLast7Days distinct learners who opened a lesson in the 7 days before {@code now}
 */
public record PlatformEnrolmentStats(
        long totalEnrolments,
        long newEnrolmentsLast30Days,
        long completionsLast30Days,
        long activeLearnersLast7Days) {
}

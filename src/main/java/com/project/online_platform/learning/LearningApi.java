package com.project.online_platform.learning;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Public API of the Learning module for other modules (read-only). */
public interface LearningApi {

    /** True when the user has an ACTIVE or COMPLETED enrolment: may study, take quizzes, join discussions. */
    boolean isEnrolled(UUID userId, UUID courseId);

    /** Enrolments of a course, newest activity first; status may be null for all. */
    Page<EnrolmentSummary> findCourseEnrolments(UUID courseId, EnrolmentStatus status, Pageable pageable);

    /** Platform figures at {@code now} (the 30 and 7 day windows end there). */
    PlatformEnrolmentStats platformStats(Instant now);

    /** Stats of every course that has at least one enrolment. */
    List<CourseEnrolmentStats> allCourseStats();
}

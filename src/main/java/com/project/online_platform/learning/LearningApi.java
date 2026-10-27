package com.project.online_platform.learning;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Public API of the Learning module for other modules (read-only). */
public interface LearningApi {

    /** True when the user has an ACTIVE or COMPLETED enrolment: may study, take quizzes, join discussions. */
    boolean isEnrolled(UUID userId, UUID courseId);

    Optional<EnrolmentSummary> findEnrolment(UUID userId, UUID courseId);

    List<EnrolmentSummary> findUserEnrolments(UUID userId);

    /** Enrolments of a course, newest activity first; status may be null for all. */
    Page<EnrolmentSummary> findCourseEnrolments(UUID courseId, EnrolmentStatus status, Pageable pageable);

    List<LessonProgressSummary> findLessonProgress(UUID enrolmentId);

    CourseEnrolmentStats courseStats(UUID courseId);

    /** Stats of every course that has at least one enrolment. */
    List<CourseEnrolmentStats> allCourseStats();

    /** lessonId -> number of learners who completed it. */
    Map<UUID, Long> lessonCompletionCounts(UUID courseId);

    PlatformEnrolmentStats platformStats(Instant from, Instant to);

    /** Times enrolments were created in [from, to). */
    List<Instant> enrolmentTimes(Instant from, Instant to);

    /** Times enrolments were completed in [from, to). */
    List<Instant> completionTimes(Instant from, Instant to);
}

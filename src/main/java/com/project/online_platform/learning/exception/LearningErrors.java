package com.project.online_platform.learning.exception;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.project.online_platform.shared.error.ApiException;

/** Every error code of the Learning API (docs/api/learning-api.md, section 3). */
public final class LearningErrors {

    private LearningErrors() {
    }

    public static ApiException courseNotFound(UUID courseId) {
        return new ApiException(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course " + courseId + " does not exist");
    }

    public static ApiException courseNotPublished() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_NOT_PUBLISHED", "Only a published course can be enrolled in");
    }

    public static ApiException alreadyEnrolled() {
        return new ApiException(HttpStatus.CONFLICT, "ALREADY_ENROLLED", "You are already enrolled in this course");
    }

    public static ApiException enrolmentForbidden(String why) {
        return new ApiException(HttpStatus.FORBIDDEN, "ENROLMENT_FORBIDDEN", why);
    }

    public static ApiException courseTeamCannotEnrol() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_TEAM_CANNOT_ENROL",
                "The course team cannot enrol in its own course");
    }

    public static ApiException courseNotOpenForEnrolment() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_NOT_OPEN_FOR_ENROLMENT",
                "This course does not take new enrolments");
    }

    public static ApiException notEnrolled() {
        return new ApiException(HttpStatus.FORBIDDEN, "NOT_ENROLLED", "You are not enrolled in this course");
    }

    /**
     * The learner is enrolled but the role-permission matrix no longer gives the STUDENT role {@code learning:study}.
     * Kept apart from {@link #notEnrolled()} so a client can tell "revoked by policy" from "never enrolled".
     */
    public static ApiException studyForbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "STUDY_FORBIDDEN", "You are not allowed to study in this course");
    }

    /**
     * The learner is enrolled but the course is no longer PUBLISHED (hidden by an administrator or back to DRAFT).
     * A 403 and not a 404: the enrolment and the course still exist, and the client shows "course unavailable"
     * instead of "not found". Restoring the course lifts the block without any change to the enrolment.
     */
    public static ApiException courseNotAvailable() {
        return new ApiException(HttpStatus.FORBIDDEN, "COURSE_NOT_AVAILABLE", "This course is not available right now");
    }

    public static ApiException enrolmentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ENROLMENT_NOT_FOUND", "You are not enrolled in this course");
    }

    public static ApiException enrolmentCompleted() {
        return new ApiException(HttpStatus.CONFLICT, "ENROLMENT_COMPLETED", "A completed course cannot be left");
    }

    public static ApiException lessonNotFound(UUID lessonId) {
        return new ApiException(HttpStatus.NOT_FOUND, "LESSON_NOT_FOUND", "Lesson " + lessonId + " is not in this course");
    }

    public static ApiException lessonLocked(UUID nextRequiredLessonId) {
        Map<String, Object> props = new HashMap<>();
        props.put("nextRequiredLessonId", nextRequiredLessonId);
        return new ApiException(HttpStatus.FORBIDDEN, "LESSON_LOCKED", "Complete the previous lessons first", props);
    }

    public static ApiException thresholdNotMet(int thresholdPercent) {
        return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "COMPLETION_THRESHOLD_NOT_MET",
                "Watch or read at least " + thresholdPercent + "% of the lesson first",
                Map.of("thresholdPercent", thresholdPercent));
    }

    public static ApiException invalidPosition() {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
                Map.of("errors", Map.of("position", "send positionSeconds or positionPercent")));
    }

    public static ApiException notCourseTeam() {
        return new ApiException(HttpStatus.FORBIDDEN, "NOT_COURSE_TEAM", "Only the course team can see this");
    }

    public static ApiException syncBatchTooLarge(int max) {
        return new ApiException(HttpStatus.BAD_REQUEST, "SYNC_BATCH_TOO_LARGE",
                "A sync request can hold at most " + max + " operations");
    }

    public static ApiException invalidStatusFilter() {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
                Map.of("errors", Map.of("status", "must be ACTIVE or COMPLETED")));
    }
}

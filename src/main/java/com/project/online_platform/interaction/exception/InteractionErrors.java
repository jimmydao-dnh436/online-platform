package com.project.online_platform.interaction.exception;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.project.online_platform.shared.error.ApiException;

/** Error codes of the Interaction API. */
public final class InteractionErrors {

    private InteractionErrors() {
    }

    public static ApiException lessonNotFound(UUID lessonId) {
        return new ApiException(HttpStatus.NOT_FOUND, "LESSON_NOT_FOUND", "Lesson " + lessonId + " does not exist");
    }

    public static ApiException courseNotFound(UUID courseId) {
        return new ApiException(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course " + courseId + " does not exist");
    }

    public static ApiException discussionForbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "DISCUSSION_FORBIDDEN",
                "Only enrolled learners and the course team can use this discussion");
    }

    public static ApiException courseHidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "COURSE_HIDDEN",
                "This course is hidden, so its discussion can no longer be changed");
    }

    public static ApiException noAnnouncementWhileHidden() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_HIDDEN",
                "This course is hidden, so it cannot send announcements");
    }

    public static ApiException noReminderWhileHidden() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_HIDDEN",
                "This course is hidden, so its deadline reminders cannot be created or changed");
    }

    public static ApiException commentNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "COMMENT_NOT_FOUND", "Comment not found");
    }

    public static ApiException commentForbidden(String why) {
        return new ApiException(HttpStatus.FORBIDDEN, "COMMENT_FORBIDDEN", why);
    }

    public static ApiException invalidReplyTarget() {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
                Map.of("errors", Map.of("parentCommentId",
                        "must be a visible root comment of the same lesson")));
    }

    public static ApiException notCourseManager() {
        return new ApiException(HttpStatus.FORBIDDEN, "NOT_COURSE_TEAM", "Only the course owner can do this");
    }

    public static ApiException cannotReportOwnComment() {
        return new ApiException(HttpStatus.BAD_REQUEST, "CANNOT_REPORT_OWN_COMMENT",
                "You cannot report your own comment");
    }

    public static ApiException alreadyReported() {
        return new ApiException(HttpStatus.CONFLICT, "ALREADY_REPORTED",
                "You already have an open report for this comment");
    }

    public static ApiException reportNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND", "Report not found");
    }

    public static ApiException reportAlreadyResolved(String status) {
        return new ApiException(HttpStatus.CONFLICT, "REPORT_ALREADY_RESOLVED", "This report is already " + status);
    }

    /**
     * Two administrators decided the same report at the same moment; the other decision committed first. Same code
     * as a report that was already decided when it was loaded, because for the client both mean "someone else
     * decided this report" (docs: admin-api.md, resolve a report).
     */
    public static ApiException reportDecidedConcurrently() {
        return new ApiException(HttpStatus.CONFLICT, "REPORT_ALREADY_RESOLVED",
                "This report was decided by another administrator at the same time");
    }

    public static ApiException notificationNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND", "Notification not found");
    }

    public static ApiException deadlineReminderNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "DEADLINE_REMINDER_NOT_FOUND", "Deadline reminder not found");
    }

    public static ApiException deadlineReminderAlreadySent() {
        return new ApiException(HttpStatus.CONFLICT, "DEADLINE_REMINDER_ALREADY_SENT",
                "Learners were already reminded, so this deadline can no longer be changed or deleted");
    }

    public static ApiException invalidDeadline(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
                Map.of("errors", Map.of("dueAt", detail)));
    }

    public static ApiException deadlineTooSoon(long minimumLeadSeconds) {
        return new ApiException(HttpStatus.BAD_REQUEST, "DEADLINE_TOO_SOON",
                "The deadline is too close for learners to be reminded in time",
                Map.of("errors", Map.of("dueAt", "must be more than " + minimumLeadSeconds + " seconds from now"),
                        "minimumLeadSeconds", minimumLeadSeconds));
    }

    public static ApiException invalidReportStatus() {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
                Map.of("errors", Map.of("status", "must be OPEN, RESOLVED or DISMISSED")));
    }
}

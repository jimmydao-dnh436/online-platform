package com.project.online_platform.course.exception;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;

import com.project.online_platform.shared.error.ApiException;

/** Error codes of the Course module. */
public final class CourseErrors {

    private CourseErrors() {
    }

    public static ApiException courseNotFound(UUID id) {
        return new ApiException(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course not found: " + id);
    }

    public static ApiException courseNotFoundBySlug(String slug) {
        return new ApiException(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course not found: " + slug);
    }

    public static ApiException categoryNotFound(UUID id) {
        return new ApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found: " + id);
    }

    public static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "COURSE_FORBIDDEN",
                "You do not have permission to do this in this course");
    }

    public static ApiException invalidVisibility(String from, String to) {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_VISIBILITY_CHANGE",
                "A " + from + " course cannot be changed to " + to);
    }

    public static ApiException notReadyToPublish() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_NOT_READY_TO_PUBLISH",
                "Add at least one chapter and one lesson with material before publishing");
    }

    public static ApiException teamMemberNotFound(UUID userId) {
        return new ApiException(HttpStatus.NOT_FOUND, "COURSE_TEAM_MEMBER_NOT_FOUND",
                "Course team member not found: " + userId);
    }

    public static ApiException teamMemberExists() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_TEAM_MEMBER_EXISTS",
                "This user is already a teaching assistant of the course");
    }

    public static ApiException cannotAddOwner() {
        return new ApiException(HttpStatus.CONFLICT, "CANNOT_ADD_OWNER",
                "The course owner is already a member of the course team");
    }

    public static ApiException cannotRemoveOwner() {
        return new ApiException(HttpStatus.CONFLICT, "CANNOT_REMOVE_OWNER",
                "The course owner cannot be removed from the course team");
    }

    public static ApiException cannotChangeOwnerPermission() {
        return new ApiException(HttpStatus.CONFLICT, "CANNOT_CHANGE_OWNER_PERMISSION",
                "The course owner always has grading permission");
    }

    public static ApiException teamLimitReached(int maxMembers) {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_TEAM_LIMIT_REACHED",
                "A course cannot have more than " + maxMembers + " teaching assistants");
    }

    /**
     * The target account of "add teaching assistant" does not exist or is not ACTIVE (locked or deleted). The two
     * cases share one answer on purpose, so the endpoint cannot be used to probe which user ids exist. The body
     * keeps the {@code errors} map of {@link #invalidField}, keyed by the request field that named the account.
     */
    public static ApiException teamUserNotAvailable(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, "TEAM_USER_NOT_AVAILABLE", "Validation failed",
                Map.of("errors", Map.of(field, "must be an active account")));
    }

    /** A learner of the course cannot also be its assistant: assistants see answers and may grade. */
    public static ApiException teamUserEnrolled() {
        return new ApiException(HttpStatus.CONFLICT, "TEAM_USER_ENROLLED",
                "A learner of this course, including one who completed it, cannot be added as an assistant");
    }

    public static ApiException sectionNotFound(UUID id) {
        return new ApiException(HttpStatus.NOT_FOUND, "SECTION_NOT_FOUND", "Section not found: " + id);
    }

    public static ApiException lessonNotFound(UUID id) {
        return new ApiException(HttpStatus.NOT_FOUND, "LESSON_NOT_FOUND", "Lesson not found: " + id);
    }

    public static ApiException sectionNotEmpty() {
        return new ApiException(HttpStatus.CONFLICT, "SECTION_NOT_EMPTY",
                "Delete the lessons of this section first");
    }

    /** The unique slug was taken by a concurrent request after this request chose it; the client may retry. */
    public static ApiException slugConflict() {
        return new ApiException(HttpStatus.CONFLICT, "SLUG_CONFLICT",
                "Another request used the same slug at the same time, please retry");
    }

    /** The editor form was built from an older state of the course than the stored one. */
    public static ApiException versionConflict() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_VERSION_CONFLICT",
                "The course was changed by someone else, reload it and apply your edit again");
    }

    /** An administrator hid this course; the owner cannot change its visibility until an administrator restores it. */
    public static ApiException hiddenByAdmin() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_HIDDEN_BY_ADMIN",
                "An administrator hid this course; only an administrator can change its visibility");
    }

    /**
     * An administrator asked to restore a HIDDEN course that its owner hid. That decision is the owner's, so the
     * administrator path refuses it instead of overriding it (the mirror of {@link #hiddenByAdmin()}).
     */
    public static ApiException notHiddenByAdmin() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_NOT_HIDDEN_BY_ADMIN",
                "This course was hidden by its owner, so an administrator cannot restore it");
    }

    /**
     * Chapters, lessons and lesson material can only change while the course is a DRAFT. After publishing (and
     * while hidden) learners may already hold progress on them, so the structure is frozen.
     */
    public static ApiException contentLocked() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_CONTENT_LOCKED",
                "Chapters and lessons can only be changed while the course is a draft");
    }

    public static ApiException invalidField(String field, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
                Map.of("errors", Map.of(field, detail)));
    }
}

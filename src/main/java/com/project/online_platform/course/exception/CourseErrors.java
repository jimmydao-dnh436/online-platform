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

    public static ApiException categoryNotFound(Long id) {
        return new ApiException(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found: " + id);
    }

    public static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "COURSE_FORBIDDEN",
                "Only the course team can change this course");
    }

    public static ApiException notEditable() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_NOT_EDITABLE",
                "The course cannot be edited while it is waiting for approval");
    }

    public static ApiException invalidVisibility(String from, String to) {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_VISIBILITY_CHANGE",
                "A " + from + " course cannot be changed to " + to);
    }

    public static ApiException notReadyToPublish() {
        return new ApiException(HttpStatus.CONFLICT, "COURSE_NOT_READY_TO_PUBLISH",
                "Add at least one chapter and one lesson with material before publishing");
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

    public static ApiException invalidField(String field, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
                Map.of("errors", Map.of(field, detail)));
    }

    public static ApiException invalidMaterial(String detail) {
        return invalidField("material", detail);
    }
}

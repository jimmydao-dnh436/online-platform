package com.project.online_platform.admin.exception;

import java.util.Map;

import org.springframework.http.HttpStatus;

import com.project.online_platform.shared.error.ApiException;

/** Error codes of the Administration API (docs/api/admin-api.md, section 3). */
public final class AdminErrors {

    private AdminErrors() {
    }

    public static ApiException featureNotReady(String module) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "FEATURE_NOT_READY",
                "This function needs the " + module + " module, which is not available yet");
    }

    public static ApiException userNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found");
    }

    public static ApiException cannotLockSelf() {
        return new ApiException(HttpStatus.CONFLICT, "CANNOT_LOCK_SELF", "You cannot lock your own account");
    }

    public static ApiException cannotLockAdmin() {
        return new ApiException(HttpStatus.CONFLICT, "CANNOT_LOCK_ADMIN",
                "Administrator accounts are managed by the platform operators");
    }

    public static ApiException courseNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", "Course not found");
    }

    public static ApiException invalidVisibilityChange(String from, String to) {
        return new ApiException(HttpStatus.CONFLICT, "INVALID_VISIBILITY_CHANGE",
                "A " + from + " course cannot be changed to " + to + " by an administrator");
    }

    public static ApiException reportNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "REPORT_NOT_FOUND", "Report not found");
    }

    public static ApiException reportAlreadyResolved(String status) {
        return new ApiException(HttpStatus.CONFLICT, "REPORT_ALREADY_RESOLVED", "This report is already " + status);
    }

    public static ApiException invalidDateRange(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
                Map.of("errors", Map.of("from", detail)));
    }

    public static ApiException invalidFilter(String field, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Validation failed",
                Map.of("errors", Map.of(field, detail)));
    }
}

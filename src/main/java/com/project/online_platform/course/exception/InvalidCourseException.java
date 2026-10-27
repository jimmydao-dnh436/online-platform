package com.project.online_platform.course.exception;

import org.springframework.http.HttpStatus;

import com.project.online_platform.shared.error.ApiException;

/** Invalid course input (400). */
public class InvalidCourseException extends ApiException {

    public InvalidCourseException(String message) {
        super(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }
}

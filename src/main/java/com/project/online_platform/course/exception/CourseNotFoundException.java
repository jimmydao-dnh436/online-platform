package com.project.online_platform.course.exception;

import org.springframework.http.HttpStatus;

import com.project.online_platform.shared.error.ApiException;

public class CourseNotFoundException extends ApiException {

    public CourseNotFoundException(String message) {
        super(HttpStatus.NOT_FOUND, "COURSE_NOT_FOUND", message);
    }
}

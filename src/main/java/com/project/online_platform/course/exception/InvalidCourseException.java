package com.project.online_platform.course.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;
@ResponseStatus(HttpStatus.BAD_REQUEST)

// Bản tì kiếm ko hợp lệ
public class InvalidCourseException extends RuntimeException {
    public InvalidCourseException(String message) { 
        super(message); 
    }
}
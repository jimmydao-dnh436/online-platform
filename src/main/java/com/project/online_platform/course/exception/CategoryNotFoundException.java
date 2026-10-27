package com.project.online_platform.course.exception;

import org.springframework.http.HttpStatus;

import com.project.online_platform.shared.error.ApiException;

public class CategoryNotFoundException extends ApiException {

    public CategoryNotFoundException(Long id) {
        super(HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found: " + id);
    }
}

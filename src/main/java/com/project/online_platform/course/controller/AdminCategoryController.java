package com.project.online_platform.course.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.service.CategoryService;


/**
 * Administrator view of the categories. Unlike {@code GET /api/v1/categories}, it also returns PRIVATE ones, so an
 * administrator can find a hidden category and make it PUBLIC again.
 */
@RestController
@RequestMapping("/api/v1/admin/categories")
public class AdminCategoryController {

    private final CategoryService categoryService;

    public AdminCategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    /**
     * Pages through all categories, sorted by title then id.
     * A {@code visibility} value other than PUBLIC/PRIVATE is a 400 (type mismatch, handled by the shared advice).
     * Needs the platform permission {@code category:manage} (ADMIN role).
     */
    @PreAuthorize("hasAuthority('category:manage')")
    @GetMapping
    public PageResponse<CategoryResponse> list(@RequestParam(required = false) CategoryStatus visibility,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return categoryService.listAllForAdmin(visibility, page, size);
    }
}

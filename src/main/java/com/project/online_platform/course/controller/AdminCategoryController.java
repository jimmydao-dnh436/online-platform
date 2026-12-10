package com.project.online_platform.course.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.service.CategoryService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Administrator view of the categories. Unlike {@code GET /api/v1/categories}, it also returns PRIVATE ones, so an
 * administrator can find a hidden category and make it PUBLIC again.
 */
@RestController
@RequestMapping("/api/v1/admin/categories")
public class AdminCategoryController {

    private final CategoryService categoryService;
    private final CurrentUserProvider currentUser;

    public AdminCategoryController(CategoryService categoryService, CurrentUserProvider currentUser) {
        this.categoryService = categoryService;
        this.currentUser = currentUser;
    }

    /**
     * Pages through all categories, sorted by title then id.
     * A {@code visibility} value other than PUBLIC/PRIVATE is a 400 (type mismatch, handled by the shared advice).
     */
    @GetMapping
    public PageResponse<CategoryResponse> list(@RequestParam(required = false) CategoryStatus visibility,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size, HttpServletRequest request) {
        currentUser.requireAdmin(request);
        return categoryService.listAllForAdmin(visibility, page, size);
    }
}

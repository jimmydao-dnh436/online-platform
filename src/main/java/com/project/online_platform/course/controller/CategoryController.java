package com.project.online_platform.course.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.course.dto.request.ChangeCategoryVisibilityRequest;
import com.project.online_platform.course.dto.request.CreateCategoryRequest;
import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.dto.response.PublicCategoryResponse;
import com.project.online_platform.course.service.CategoryService;
import com.project.online_platform.shared.security.CurrentUserProvider;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;


/** UC-CRS-01: category options for the public catalogue filter. */
@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

    private final CategoryService categoryService;
    private final CurrentUserProvider userProvider;

    public CategoryController(CategoryService categoryService, CurrentUserProvider currentUserProvider) {
        this.categoryService = categoryService;
        this.userProvider = currentUserProvider;
    }
    
    /** List all the categories to the frontend when accessing the home page, so the user can choose one to filter the courses. */
    @GetMapping
    public List<PublicCategoryResponse> list() {
        return categoryService.listCategories();
    }

    /** Only an admin can create a category, so it exists before instructors choose one when creating a course. */
    @PreAuthorize("hasAuthority('category:manage')")
    @PostMapping("/add")
    public CategoryResponse createCategory(@Valid @RequestBody CreateCategoryRequest body, HttpServletRequest request) {
        return categoryService.createCategory(userProvider.requireUserId(request), body);
    }

    /** The platform permission {@code category:manage} is held by the ADMIN role only. */
    @PreAuthorize("hasAuthority('category:manage')")
    @PatchMapping("/{categoryId}/visibility")
    public CategoryResponse changeCategoryVisibility(@PathVariable UUID categoryId,
    @Valid @RequestBody ChangeCategoryVisibilityRequest body, HttpServletRequest request)
    {
        return categoryService.changeCategoryVisibility(userProvider.requireUserId(request), categoryId,
                body.visibility());
    }

}

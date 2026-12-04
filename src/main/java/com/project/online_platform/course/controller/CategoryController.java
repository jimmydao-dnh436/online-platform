package com.project.online_platform.course.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.project.online_platform.course.dto.request.ChangeCategoryVisibilityRequest;
import com.project.online_platform.course.dto.request.CreateCategoryRequest;
import com.project.online_platform.course.dto.response.CategoryResponse;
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
    
    /**List all the categories to the frontend when accessing the home page, so the user can chose one to filter the courses */
    @GetMapping
    public List<CategoryResponse> list() {
        return categoryService.listCategories();
    }

    /**Only admin can create category, the it is created before so instructors can choose one whenn creating course*/
    @PostMapping("/add")
    public CategoryResponse createCategory(@Valid @RequestBody CreateCategoryRequest body, HttpServletRequest request) {
        userProvider.requireAdmin(request);
        return categoryService.createCategory(userProvider.requireUserId(request), body);
    }

    @PatchMapping("/{categoryId}/visibility")
    public CategoryResponse changeCategoryVisibility(@PathVariable UUID categoryId,
    @Valid @RequestBody ChangeCategoryVisibilityRequest body, HttpServletRequest request)
    {
        userProvider.requireAdmin(request);
        return categoryService.changeCategoryVisibility(categoryId, body.visibility());
    }

    @DeleteMapping("/{categoryId}")
    public ResponseEntity<Void> deleteCategory(@PathVariable UUID categoryId, HttpServletRequest request)
    {
        userProvider.requireAdmin(request);
        categoryService.deleteCategory(categoryId);
        return ResponseEntity.noContent().build();
    }
    
}

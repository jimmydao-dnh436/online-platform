package com.project.online_platform.course.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.entity.Category;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.repository.CategoryRepository;

/** UC-CRS-01: categories available to the public catalogue filter. */
@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;

    public CategoryService(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listCategories() {
        return categoryRepository.findAllByStatusOrderByTitleAsc(CategoryStatus.PUBLIC).stream()
                .map(CategoryService::toResponse)
                .toList();
    }

    private static CategoryResponse toResponse(Category category) {
        return new CategoryResponse(category.getId(), category.getTitle(), category.getSlug());
    }
}

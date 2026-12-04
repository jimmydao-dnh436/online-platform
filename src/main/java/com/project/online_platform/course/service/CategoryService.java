package com.project.online_platform.course.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.request.CreateCategoryRequest;
import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.course.utils.SlugUtils;

/** UC-CRS-01: categories available to the public catalogue filter. */
@Service
@Transactional 
public class CategoryService {
    
    private static final int MAX_SLUG_BASE_LENGTH = 180;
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
    
    public CategoryResponse createCategory(UUID adminId, CreateCategoryRequest request)
    {
        CategoryEntity newCategory = CategoryEntity.of(request);
        newCategory.setSlug(generateUniqueSlug(request.title()));
        newCategory.setCreatedBy(adminId);
        return toResponse(categoryRepository.save(newCategory));
    }

    public CategoryResponse changeCategoryVisibility(UUID categoryId, CategoryStatus targeStatus)
    {
        CategoryEntity category = categoryRepository.findById(categoryId)
        .orElseThrow(() -> CourseErrors.categoryNotFound(categoryId));

        if (targeStatus == null) throw CourseErrors.invalidField("visibility", "is required");

        if (targeStatus == category.getStatus()) return toResponse(category);

        category.setStatus(targeStatus);
        return toResponse(categoryRepository.save(category));
    }

    public void deleteCategory(UUID categoryId)
    {
        CategoryEntity category = categoryRepository.findById(categoryId)
        .orElseThrow(() -> CourseErrors.categoryNotFound(categoryId));

        categoryRepository.delete(category);
    }


    // ============= Internal fucntions =============
    private static CategoryResponse toResponse(CategoryEntity category) {
        return new CategoryResponse(category.getId(), category.getTitle(), category.getDescription(), category.getStatus(),
        category.getSlug(), category.getCreatedAt(), category.getCreatedBy());
    }

    private String generateUniqueSlug(String title) {
        String base = SlugUtils.slugify(title);
        if (base.length() > MAX_SLUG_BASE_LENGTH) {
            base = base.substring(0, MAX_SLUG_BASE_LENGTH);
        }
        String slug = base;
        int suffix = 2;
        while (categoryRepository.existsBySlug(slug)) { //fixed here as well
            slug = base + "-" + suffix++;
        }
        return slug;
    }
}

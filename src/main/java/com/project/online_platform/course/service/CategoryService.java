package com.project.online_platform.course.service;

import java.util.Map;
import java.util.List;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.request.CreateCategoryRequest;
import com.project.online_platform.course.dto.response.CategoryResponse;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.dto.response.PublicCategoryResponse;
import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.exception.ConstraintViolations;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.course.utils.SlugUtils;
import com.project.online_platform.shared.AuditEvent;
import com.project.online_platform.shared.web.Pages;

/**
 * UC-CRS-01: categories available to the public catalogue filter, and their administration. Categories are never
 * deleted: an administrator switches them between PUBLIC and PRIVATE.
 */
@Service
@Transactional
public class CategoryService {

    private static final int MAX_SLUG_BASE_LENGTH = 180;
    private static final int MAX_PAGE_SIZE = 50;
    /** Name of the unique constraint on {@code categories.slug} (migration V3). */
    private static final String SLUG_CONSTRAINT = "uk_categories_slug";

    private final CategoryRepository categoryRepository;
    /** Announces completed administrator actions; the Administration module stores them after commit. */
    private final ApplicationEventPublisher events;

    public CategoryService(CategoryRepository categoryRepository, ApplicationEventPublisher events) {
        this.categoryRepository = categoryRepository;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<PublicCategoryResponse> listCategories() {
        return categoryRepository.findAllByStatusOrderByTitleAsc(CategoryStatus.PUBLIC).stream()
                .map(category -> new PublicCategoryResponse(category.getId(), category.getTitle(),
                        category.getDescription(), category.getStatus(), category.getSlug(), category.getCreatedAt()))
                .toList();
    }

    /**
     * Administrator listing of PUBLIC and PRIVATE categories, so a hidden category can be found again and restored.
     * Sorted by title then id so paging is stable.
     *
     * @param visibility optional filter; null lists both
     */
    @Transactional(readOnly = true)
    public PageResponse<CategoryResponse> listAllForAdmin(CategoryStatus visibility, int page, int size) {
        Pageable pageable = PageRequest.of(Pages.index(page, clampSize(size)), clampSize(size),
                Sort.by(Sort.Order.asc("title"), Sort.Order.asc("id")));
        Page<CategoryEntity> categories = visibility == null
                ? categoryRepository.findAll(pageable)
                : categoryRepository.findAllByStatus(visibility, pageable);
        return PageResponse.of(categories.map(CategoryService::toResponse));
    }

    public CategoryResponse createCategory(UUID adminId, CreateCategoryRequest request)
    {
        CategoryEntity newCategory = CategoryEntity.of(request);
        newCategory.setSlug(generateUniqueSlug(request.title()));
        newCategory.setCreatedBy(adminId);
        try {
            // Flush inside the try block so a unique-slug race is seen here and not later at commit time.
            CategoryEntity saved = categoryRepository.saveAndFlush(newCategory);
            // Published inside the transaction: the entry is stored only if this create commits (FR-ADM-09).
            events.publishEvent(new AuditEvent(adminId, "CATEGORY_CREATED", "CATEGORY", saved.getId().toString(), null,
                    Map.of("title", abbreviate(saved.getTitle()), "status", saved.getStatus().name()), null));
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            if (ConstraintViolations.isUniqueViolationOf(ex, SLUG_CONSTRAINT)) {
                throw CourseErrors.slugConflict();
            }
            throw ex;
        }
    }

    /**
     * Switches a category between PUBLIC and PRIVATE. The row is read with {@code FOR UPDATE}, which waits for any
     * course create/move that holds the category under {@code FOR SHARE}; once this commits, a later assignment
     * to the category is refused. Courses that already use the category are not touched.
     */
    public CategoryResponse changeCategoryVisibility(UUID adminId, UUID categoryId, CategoryStatus targetStatus)
    {
        CategoryEntity category = categoryRepository.findByIdForUpdate(categoryId)
        .orElseThrow(() -> CourseErrors.categoryNotFound(categoryId));

        if (targetStatus == null) throw CourseErrors.invalidField("visibility", "is required");

        if (targetStatus == category.getStatus()) return toResponse(category);

        CategoryStatus previous = category.getStatus();
        category.setStatus(targetStatus);
        CategoryEntity saved = categoryRepository.save(category);
        // Only a real change is audited; the idempotent repeat above returns before reaching this point.
        events.publishEvent(new AuditEvent(adminId, "CATEGORY_VISIBILITY_CHANGED", "CATEGORY", categoryId.toString(),
                null, Map.of("from", previous.name(), "to", targetStatus.name()), null));
        return toResponse(saved);
    }


    // ============= Internal functions =============
    private static CategoryResponse toResponse(CategoryEntity category) {
        return new CategoryResponse(category.getId(), category.getTitle(), category.getDescription(), category.getStatus(),
        category.getSlug(), category.getCreatedAt(), category.getCreatedBy());
    }

    /** Detail values are capped by the audit table; a title is at most 200 characters, so this is a safety net. */
    private static String abbreviate(String text) {
        return text == null || text.length() <= 200 ? text : text.substring(0, 200);
    }

    private static int clampSize(int size) {
        return size < 1 ? 20 : Math.min(size, MAX_PAGE_SIZE);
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

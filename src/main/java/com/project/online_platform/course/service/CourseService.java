package com.project.online_platform.course.service;

import java.time.Instant;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.InstructorCourseItem;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CategoryEntity;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.exception.ConstraintViolations;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseSpecification;
import com.project.online_platform.course.utils.SlugUtils;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.shared.web.HttpUrls;
import com.project.online_platform.shared.web.Pages;

/** UC-CRS-03 Create and edit course, UC-CRS-06 Change course visibility, UC-CRS-07 My courses. */
@Service
public class CourseService {

    private static final int MAX_SLUG_BASE_LENGTH = 180;
    private static final int MAX_PAGE_SIZE = 50;
    /** Name of the unique constraint on {@code courses.slug} (migration V3). */
    private static final String SLUG_CONSTRAINT = "uk_courses_slug";

    private final CourseRepository courseRepository;
    private final CategoryRepository categoryRepository;
    private final CourseMapper courseMapper;
    private final CourseAccess courseAccess;
    /** Shared with the administrator's restore, so both paths apply the same publish rule. */
    private final CoursePublishPolicy publishPolicy;

    public CourseService(CourseRepository courseRepository, CategoryRepository categoryRepository,
            CourseMapper courseMapper, CourseAccess courseAccess, CoursePublishPolicy publishPolicy) {
        this.courseRepository = courseRepository;
        this.categoryRepository = categoryRepository;
        this.courseMapper = courseMapper;
        this.courseAccess = courseAccess;
        this.publishPolicy = publishPolicy;
    }

    /** FR-CRS-05: a new course starts as a Draft owned by the caller. */
    @Transactional
    public CourseResponse createCourse(UUID instructorId, CreateCourseRequest request) {
        if (request.title() == null || request.title().isBlank()) {
            throw CourseErrors.invalidField("title", "Title is required");
        }
        if (request.level() == null) {
            throw CourseErrors.invalidField("level", "Level is required");
        }
        requireHttpThumbnail(request.thumbnailUrl());
        // FOR SHARE on the category: a concurrent "make PRIVATE" waits for this insert, or this call sees PRIVATE.
        CategoryEntity category = requireAssignableCategory(request.categoryId());

        Course course = courseMapper.toEntity(request);
        course.setCategory(category);
        course.setInstructorId(instructorId);
        course.setStatus(CourseStatus.DRAFT);
        course.setSlug(generateUniqueSlug(course.getTitle()));

        try {
            // Flush now so a unique-slug race surfaces inside this try block and not later at commit time.
            return courseMapper.toResponse(courseRepository.saveAndFlush(course));
        } catch (DataIntegrityViolationException ex) {
            if (ConstraintViolations.isUniqueViolationOf(ex, SLUG_CONSTRAINT)) {
                // Another request inserted the same slug between our existsBySlug check and the INSERT. No retry:
                // the transaction is already aborted by the database, so this call must not write again.
                throw CourseErrors.slugConflict();
            }
            throw ex;
        }
    }

    /**
     * FR-CRS-06: only the owner may edit; the slug stays stable to keep public links working.
     * The course row is locked first, then {@code expectedVersion} is compared, so two edits built from the same
     * version cannot both succeed.
     */
    // Null field in the UpdateCourseRequest means not changing that field
    @Transactional
    public CourseResponse updateCourse(UUID instructorId, UUID courseId, UpdateCourseRequest request) {
        // Editing the introduction of a course is the permission COURSE_UPDATE.
        Course course = courseAccess.requirePermissionForUpdate(courseId, instructorId, Permission.COURSE_UPDATE);
        requireExpectedVersion(course, request.expectedVersion());

        // if the title is not null means to change the title, it cannot be blank
        if (request.title() != null) {
            String title = request.title().trim();
            if (title.isBlank()) {
                throw CourseErrors.invalidField("title", "Title is required");
            }
            course.setTitle(title);
        }
        if (request.subtitle() != null) {
            course.setSubtitle(normalizeNullable(request.subtitle()));
        }
        if (request.description() != null) {
            course.setDescription(normalizeNullable(request.description()));
        }
        if (request.requirements() != null) {
            course.setRequirements(normalizeNullable(request.requirements()));
        }
        if (request.thumbnailUrl() != null) {
            requireHttpThumbnail(request.thumbnailUrl());
            course.setThumbnailUrl(normalizeNullable(request.thumbnailUrl()));
        }
        // The editor often sends back the category it loaded. Keeping the current category is always allowed, even
        // after it became PRIVATE; only a move to a different category requires the target to be PUBLIC.
        if (request.categoryId() != null && !request.categoryId().equals(course.getCategory().getId())) {
            course.setCategory(requireAssignableCategory(request.categoryId()));
        }
        if (request.level() != null) {
            course.setLevel(request.level());
        }

        return courseMapper.toResponse(flushVersioned(course));
    }

    @Transactional(readOnly = true)
    public CourseResponse getCourse(UUID instructorId, UUID courseId) {
        // The editor view is read with the same permission that allows editing the course introduction.
        return courseMapper.toResponse(courseAccess.requirePermission(courseId, instructorId,
                Permission.COURSE_UPDATE));
    }

    /** FR-CRS-12: the caller's courses, newest update first. */
    @Transactional(readOnly = true)
    public PageResponse<InstructorCourseItem> listCourses(UUID instructorId, String keyword, CourseStatus status,
            int page, int size) {
        Pageable pageable = PageRequest.of(Pages.index(page, clampSize(size)), clampSize(size),
                Sort.by(Sort.Direction.DESC, Course::getUpdatedAt).and(Sort.by(Sort.Direction.DESC, Course::getId)));
        Page<InstructorCourseItem> courses = courseRepository
                .findAll(CourseSpecification.byInstructor(instructorId, keyword, status), pageable)
                .map(CourseMapper::toInstructorItem);
        return PageResponse.of(courses);
    }

    /**
     * FR-CRS-11. The course team publishes/hides its own course; a course can be published only after it
     * has at least one chapter and one lesson with material.
     */
    @Transactional
    public CourseResponse changeVisibility(UUID instructorId, UUID courseId, CourseStatus target,
            Long expectedVersion) {
        // Check order: ownership (403/404), then version (409), then the visibility rules.
        // Publishing and hiding is its own permission, so it can be granted apart from editing the introduction.
        Course course = courseAccess.requirePermissionForUpdate(courseId, instructorId,
                Permission.COURSE_VISIBILITY);
        requireExpectedVersion(course, expectedVersion);
        CourseStatus current = course.getStatus();

        if (target == null) {
            throw CourseErrors.invalidField("visibility", "is required");
        }
        if (target != CourseStatus.PUBLISHED && target != CourseStatus.HIDDEN) {
            throw CourseErrors.invalidVisibility(current.name(), target.name());
        }
        // An administrator hide is not the owner's to undo (and the owner has nothing left to hide). Asking for the
        // state the course is already in still returns the current course below.
        if (course.isHiddenByAdmin() && target != current) {
            throw CourseErrors.hiddenByAdmin();
        }
        if (current == target) {
            return courseMapper.toResponse(course);
        }

        if (target == CourseStatus.HIDDEN) {
            if (current != CourseStatus.PUBLISHED) {
                throw CourseErrors.invalidVisibility(current.name(), target.name());
            }
            course.setStatus(CourseStatus.HIDDEN);
        } else {
            if (current != CourseStatus.DRAFT && current != CourseStatus.HIDDEN) {
                throw CourseErrors.invalidVisibility(current.name(), target.name());
            }
            if (!publishPolicy.isPublishable(courseId)) {
                throw CourseErrors.notReadyToPublish();
            }
            course.setStatus(CourseStatus.PUBLISHED);
            if (course.getPublishedAt() == null) {
                course.setPublishedAt(Instant.now());
            }
        }

        return courseMapper.toResponse(flushVersioned(course));
    }

    /** 409 when the caller's copy of the course is not the stored one. */
    private static void requireExpectedVersion(Course course, Long expectedVersion) {
        if (expectedVersion == null) {
            throw CourseErrors.invalidField("expectedVersion", "is required");
        }
        if (course.getVersion() != expectedVersion) {
            throw CourseErrors.versionConflict();
        }
    }

    /**
     * Writes the pending changes now, so the version Hibernate increments is already on the entity when the
     * response is built (otherwise the response would carry the old version until commit). The version only
     * moves when the entity is really dirty, so an edit that changes nothing keeps it. The row lock makes an
     * optimistic-lock failure unlikely here; it is still mapped to the same 409 code as a safety net.
     */
    private Course flushVersioned(Course course) {
        try {
            return courseRepository.saveAndFlush(course);
        } catch (ObjectOptimisticLockingFailureException ex) {
            throw CourseErrors.versionConflict();
        }
    }

    /**
     * Loads the category a course is about to be assigned to, under {@code FOR SHARE} so a concurrent change to
     * PRIVATE is ordered against this assignment. Callers hold the course lock first (Course -> Category).
     */
    private CategoryEntity requireAssignableCategory(UUID categoryId) {
        if (categoryId == null) {
            throw CourseErrors.invalidField("categoryId", "is required");
        }
        CategoryEntity category = categoryRepository.findByIdForShare(categoryId)
                .orElseThrow(() -> CourseErrors.categoryNotFound(categoryId));
        if (category.getStatus() != CategoryStatus.PUBLIC) {
            throw CourseErrors.invalidField("categoryId", "Category is not available");
        }
        return category;
    }

    /**
     * The thumbnail is rendered as an image source on public pages, so a stored {@code javascript:} or {@code data:}
     * value would reach every visitor's browser. Null or blank means "no thumbnail" and is allowed.
     */
    private static void requireHttpThumbnail(String thumbnailUrl) {
        if (thumbnailUrl != null && !thumbnailUrl.isBlank() && !HttpUrls.isHttpUrl(thumbnailUrl.trim())) {
            throw CourseErrors.invalidField("thumbnailUrl", "must be an absolute http or https URL");
        }
    }

    private static String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.trim();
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
        while (courseRepository.existsBySlug(slug)) {
            slug = base + "-" + suffix++;
        }
        return slug;
    }
}

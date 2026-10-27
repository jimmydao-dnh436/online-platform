package com.project.online_platform.course.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.request.UpdateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.InstructorCourseItem;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.Category;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.exception.CategoryNotFoundException;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.exception.InvalidCourseException;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseSpecification;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;
import com.project.online_platform.course.utils.SlugUtils;

/** UC-CRS-03 Create and edit course, UC-CRS-06 Change course visibility, UC-CRS-07 My courses. */
@Service
public class CourseService {

    private static final int MAX_SLUG_BASE_LENGTH = 180;
    private static final int MAX_PAGE_SIZE = 50;

    private final CourseRepository courseRepository;
    private final CategoryRepository categoryRepository;
    private final CourseMapper courseMapper;
    private final CourseAccess courseAccess;
    private final SectionRepository sectionRepository;
    private final LessonRepository lessonRepository;

    public CourseService(CourseRepository courseRepository, CategoryRepository categoryRepository,
            CourseMapper courseMapper, CourseAccess courseAccess, SectionRepository sectionRepository,
            LessonRepository lessonRepository) {
        this.courseRepository = courseRepository;
        this.categoryRepository = categoryRepository;
        this.courseMapper = courseMapper;
        this.courseAccess = courseAccess;
        this.sectionRepository = sectionRepository;
        this.lessonRepository = lessonRepository;
    }

    /** FR-CRS-05: a new course starts as a Draft owned by the caller. */
    @Transactional
    public CourseResponse createCourse(UUID instructorId, CreateCourseRequest request) {
        if (request.title() == null || request.title().isBlank()) {
            throw new InvalidCourseException("Title is required");
        }
        Category category = requirePublicCategory(request.categoryId());

        Course course = courseMapper.toEntity(request);
        course.setCategory(category);
        course.setInstructorId(instructorId);
        course.setStatus(CourseStatus.DRAFT);
        course.setPrice(request.price() == null ? BigDecimal.ZERO : request.price());
        course.setSlug(generateUniqueSlug(course.getTitle()));

        return courseMapper.toResponse(courseRepository.save(course));
    }

    /** FR-CRS-06: only the owner may edit; the slug stays stable to keep public links working. */
    @Transactional
    public CourseResponse updateCourse(UUID instructorId, UUID courseId, UpdateCourseRequest request) {
        Course course = courseAccess.requireEditable(courseId, instructorId);

        if (request.title() != null) {
            String title = request.title().trim();
            if (title.isBlank()) {
                throw new InvalidCourseException("Title is required");
            }
            course.setTitle(title);
        }
        if (request.description() != null) {
            course.setDescription(normalizeNullable(request.description()));
        }
        if (request.requirements() != null) {
            course.setRequirements(normalizeNullable(request.requirements()));
        }
        if (request.thumbnailUrl() != null) {
            course.setThumbnailUrl(normalizeNullable(request.thumbnailUrl()));
        }
        if (request.categoryId() != null) {
            course.setCategory(requirePublicCategory(request.categoryId()));
        }
        if (request.price() != null) {
            course.setPrice(request.price());
        }

        return courseMapper.toResponse(courseRepository.save(course));
    }

    @Transactional(readOnly = true)
    public CourseResponse getCourse(UUID instructorId, UUID courseId) {
        return courseMapper.toResponse(courseAccess.requireOwned(courseId, instructorId));
    }

    /** FR-CRS-12: the caller's courses, newest update first. */
    @Transactional(readOnly = true)
    public PageResponse<InstructorCourseItem> listCourses(UUID instructorId, String keyword, CourseStatus status,
            int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), clampSize(size),
                Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by(Sort.Direction.DESC, "id")));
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
    public CourseResponse changeVisibility(UUID instructorId, UUID courseId, CourseStatus target) {
        Course course = courseAccess.requireOwned(courseId, instructorId);
        CourseStatus current = course.getStatus();

        if (target == null) {
            throw CourseErrors.invalidField("visibility", "is required");
        }
        if (target != CourseStatus.PUBLISHED && target != CourseStatus.HIDDEN) {
            throw CourseErrors.invalidVisibility(current.name(), target.name());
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
            if (current != CourseStatus.DRAFT && current != CourseStatus.REJECTED
                    && current != CourseStatus.HIDDEN) {
                throw CourseErrors.invalidVisibility(current.name(), target.name());
            }
            if (!hasPublishableContent(courseId)) {
                throw CourseErrors.notReadyToPublish();
            }
            course.setStatus(CourseStatus.PUBLISHED);
            if (course.getPublishedAt() == null) {
                course.setPublishedAt(LocalDateTime.now());
            }
            course.setRejectedAt(null);
        }

        return courseMapper.toResponse(courseRepository.save(course));
    }

    private boolean hasPublishableContent(UUID courseId) {
        return sectionRepository.countByCourseId(courseId) > 0
                && lessonRepository.countWithMaterialByCourseId(courseId) > 0;
    }

    private Category requirePublicCategory(Long categoryId) {
        if (categoryId == null) {
            throw CourseErrors.invalidField("categoryId", "is required");
        }
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new CategoryNotFoundException(categoryId));
        if (category.getStatus() != CategoryStatus.PUBLIC) {
            throw new InvalidCourseException("Category is not available");
        }
        return category;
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

package com.project.online_platform.course.service;

import java.math.BigDecimal;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.entity.Category;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.exception.CategoryNotFoundException;
import com.project.online_platform.course.exception.InvalidCourseException;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.CategoryRepository;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.utils.*;

@Service
public class CourseService {

    private static final int MAX_SLUG_BASE_LENGTH = 180;   // cột slug dài 200, chừa chỗ cho hậu tố -2, -3...

    private final CourseRepository courseRepository;
    private final CategoryRepository categoryRepository;
    private final CourseMapper courseMapper;

    public CourseService(CourseRepository courseRepository,
                         CategoryRepository categoryRepository,
                         CourseMapper courseMapper) {
        this.courseRepository = courseRepository;
        this.categoryRepository = categoryRepository;
        this.courseMapper = courseMapper;
    }

    @Transactional
    public CourseResponse createCourse(Long instructorId, CreateCourseRequest request) {

        // Check Category phải tồn tại và dùng được
        
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new CategoryNotFoundException(request.categoryId()));
        if (category.getStatus() != CategoryStatus.PUBLIC) {
            throw new InvalidCourseException("Category is not available");
        }

        // Phần client được phép gửi ánh xạ vào 
        Course course = courseMapper.toEntity(request);

        // 4. Thiết lập khóa học 
        course.setCategory(category);
        course.setInstructorId(instructorId);
        course.setStatus(CourseStatus.DRAFT);
        course.setPrice(request.price() == null ? BigDecimal.ZERO : request.price());
        course.setSlug(generateUniqueSlug(course.getTitle()));

        //  Lưu và trả response
        Course saved = courseRepository.save(course);
        return courseMapper.toResponse(saved);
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
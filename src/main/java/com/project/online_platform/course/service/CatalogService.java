package com.project.online_platform.course.service;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.dto.request.CourseSort;
import com.project.online_platform.course.dto.response.CourseDetail;
import com.project.online_platform.course.dto.response.CourseSummary;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CategoryStatus;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.entity.Lesson;
import com.project.online_platform.course.entity.Section;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseSpecification;
import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;
import com.project.online_platform.shared.web.Pages;

/** UC-CRS-01 Browse and search catalogue, UC-CRS-02 View course detail. */
@Service
public class CatalogService {

    private static final int MAX_PAGE_SIZE = 50;

    private final CourseRepository courseRepository;
    private final SectionRepository sectionRepository;
    private final LessonRepository lessonRepository;

    public CatalogService(CourseRepository courseRepository, SectionRepository sectionRepository,
            LessonRepository lessonRepository) {
        this.courseRepository = courseRepository;
        this.sectionRepository = sectionRepository;
        this.lessonRepository = lessonRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<CourseSummary> search(CourseFilter filter, CourseSort sort, int page, int size) {
        int pageSize = size < 1 ? 20 : Math.min(size, MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(Pages.index(page, pageSize), pageSize,
                sort.toSort().and(Sort.by(Sort.Direction.ASC, Course::getId)));
        return PageResponse.of(courseRepository
                .findAll(CourseSpecification.byFilter(filter, CourseStatus.PUBLISHED)
                        .and(CourseSpecification.inPublicCategory()), pageable)
                .map(CourseMapper::toSummary));
    }

    @Transactional(readOnly = true)
    public CourseDetail getPublicBySlug(String slug) {
        Course course = courseRepository.findBySlugAndStatus(slug, CourseStatus.PUBLISHED)
                .filter(candidate -> candidate.getCategory().getStatus() == CategoryStatus.PUBLIC)
                .orElseThrow(() -> CourseErrors.courseNotFoundBySlug(slug));
        List<Section> sections = sectionRepository.findByCourseIdOrderByPositionAsc(course.getId());
        List<Lesson> lessons = lessonRepository.findForCourse(course.getId());
        return CourseMapper.toDetail(course, sections, lessons);
    }
}

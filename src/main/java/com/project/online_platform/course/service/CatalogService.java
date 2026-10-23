package com.project.online_platform.course.service;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.response.CourseDetail;
import com.project.online_platform.course.dto.response.CourseSummary;
import com.project.online_platform.course.dto.request.CourseFilter;
import com.project.online_platform.course.dto.request.CourseSort;
import com.project.online_platform.course.dto.response.PageResponse;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.exception.CourseNotFoundException;
import com.project.online_platform.course.mapper.CourseMapper;
import com.project.online_platform.course.repository.CourseRepository;
import com.project.online_platform.course.repository.CourseSpecification;

import lombok.RequiredArgsConstructor;

@Service 
@RequiredArgsConstructor 
public class CatalogService {
    static final int MAX_SIZE = 50;
    final CourseRepository courseRepo;

    @Transactional (readOnly = true)
    public PageResponse<CourseSummary> search(CourseFilter filter, CourseSort sort, int page, int size)
    {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.max(Math.min(size, MAX_SIZE), 1), sort.toSort());
        return PageResponse.of(courseRepo.findAll(CourseSpecification.byFilter(filter, CourseStatus.PUBLIC), pageable).map(CourseMapper::toSummary));
    }

    @Transactional (readOnly = true)
    public CourseDetail getPublicBySlug(String slug)
    {
        return courseRepo.findBySlugAndStatus(slug, CourseStatus.PUBLIC).map(CourseMapper::toDetail)
        .orElseThrow(() -> new CourseNotFoundException("Course not found:" + slug));
    }
}

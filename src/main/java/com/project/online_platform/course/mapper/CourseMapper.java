package com.project.online_platform.course.mapper;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.dto.request.CreateCourseRequest;
import com.project.online_platform.course.dto.response.CourseResponse;
import com.project.online_platform.course.dto.response.CourseDetail;
import com.project.online_platform.course.dto.response.CourseSummary;
import com.project.online_platform.course.entity.Course;

@Component
public class CourseMapper {

    // Chuyển DTO request sang entity
    public Course toEntity(CreateCourseRequest request) {
        Course course = new Course();
        course.setTitle(request.title().trim());
        course.setDescription(request.description());
        course.setRequirements(request.requirements());
        course.setThumbnailUrl(request.thumbnailUrl());
        return course;
    }

    // Chuyển entity sang DTO response
    public CourseResponse toResponse(Course course) {
        return new CourseResponse(
                course.getId(),
                course.getTitle(),
                course.getSlug(),
                course.getDescription(),
                course.getRequirements(),
                course.getThumbnailUrl(),
                course.getPrice(),
                course.getStatus(),
                course.getCategory().getId(),
                course.getCategory().getTitle(),
                course.getInstructorId(),
                course.getCreatedAt(),
                course.getUpdatedAt()
        );
        }

    public static CourseSummary toSummary(Course course)
    {
        return new CourseSummary(course.getId(), course.getSlug(), course.getTitle(), course.getThumbnailUrl(),
        course.getCategory().getTitle(), course.getPrice());
    }

    public static CourseDetail toDetail(Course course)
    {
        return new CourseDetail(course.getId(), course.getSlug(), course.getTitle(), course.getThumbnailUrl(),
        course.getDescription(), course.getCategory().getSlug(), course.getCategory().getTitle(),
        course.getPrice(), course.getStatus(), course.getPublishedAt(), course.getUpdatedAt());
    }
}
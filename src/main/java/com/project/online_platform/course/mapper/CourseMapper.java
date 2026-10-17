package com.project.online_platform.course.mapper;

import com.project.online_platform.course.dto.response.CourseDetail;
import com.project.online_platform.course.dto.response.CourseSummary;
import com.project.online_platform.course.entity.Course;

public final class CourseMapper {
    private CourseMapper() {};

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
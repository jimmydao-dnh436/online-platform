package com.project.online_platform.admin.dto;

import java.util.UUID;

import com.project.online_platform.course.CourseRef;

/** A course as the Administration API shows it (admin-api.md, 4.3): {@code status}, not {@code visibility}. */
public record AdminCourseResponse(
        UUID id,
        String title,
        String status,
        UUID ownerId,
        String ownerName,
        String thumbnailUrl,
        boolean hiddenByAdmin) {

    public static AdminCourseResponse from(CourseRef course) {
        return new AdminCourseResponse(course.id(), course.title(), course.visibility(), course.ownerId(),
                course.ownerName(), course.thumbnailUrl(), course.hiddenByAdmin());
    }
}

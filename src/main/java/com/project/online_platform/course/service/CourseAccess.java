package com.project.online_platform.course.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseStatus;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.repository.CourseRepository;

/** FR-CRS-13: every instructor action is checked against the course owner. */
@Component
public class CourseAccess {

    private final CourseRepository courses;

    public CourseAccess(CourseRepository courses) {
        this.courses = courses;
    }

    public Course requireOwned(UUID courseId, UUID userId) {
        Course course = courses.findById(courseId)
                .orElseThrow(() -> CourseErrors.courseNotFound(courseId));
        if (!course.getInstructorId().equals(userId)) {
            throw CourseErrors.forbidden();
        }
        return course;
    }

    /** Content and information cannot change while the course waits for an approval decision. */
    public Course requireEditable(UUID courseId, UUID userId) {
        Course course = requireOwned(courseId, userId);
        if (course.getStatus() == CourseStatus.PENDING_APPROVAL) {
            throw CourseErrors.notEditable();
        }
        return course;
    }
}

package com.project.online_platform.course.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.repository.CourseRepository;

/** 
 * FR-CRS-13: provide service the to check whether the user is the owner of a given course 
 */
@Component
public class CourseAccess {

    private final CourseRepository courses;

    public CourseAccess(CourseRepository courses) {
        this.courses = courses;
    }

    /**
     * Check if the user id matches the course's owner id
     * @param courseId
     * @param userId
     * @return the corresponding Course Entity
     */
    public Course requireOwned(UUID courseId, UUID userId) {
        Course course = courses.findById(courseId)
                .orElseThrow(() -> CourseErrors.courseNotFound(courseId));
        if (!course.getInstructorId().equals(userId)) {
            throw CourseErrors.forbidden();
        }
        return course;
    }
}

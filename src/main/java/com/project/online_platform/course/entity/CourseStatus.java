package com.project.online_platform.course.entity;

/**
 * Lifecycle of a course.
 * <p>
 * PUBLISHED is the only status visible in the catalogue. HIDDEN is a published course that the course team
 * or an administrator removed from the catalogue; enrolled learners keep access (OQ-04).
 */
public enum CourseStatus {
    DRAFT,
    PUBLISHED,
    HIDDEN
}

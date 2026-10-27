package com.project.online_platform.course.entity;

/**
 * Lifecycle of a course.
 * <p>
 * PUBLISHED is the only status visible in the catalogue. HIDDEN is a published course that the course team
 * or an administrator removed from the catalogue; enrolled learners keep access (OQ-04). ARCHIVED is kept
 * for the Administration filter even though the instructor archive flow (FR-CRS-16, Could) is not exposed yet.
 */
public enum CourseStatus {
    DRAFT,
    PENDING_APPROVAL,
    REJECTED,
    PUBLISHED,
    HIDDEN,
    ARCHIVED
}

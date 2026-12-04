package com.project.online_platform.learning.service;

/** State of a lesson in the course outline (FR-LRN-04). LOCKED only appears when sequential unlock is on (OQ-02). */
public enum LessonState {
    COMPLETED,
    IN_PROGRESS,
    NOT_STARTED,
    LOCKED
}

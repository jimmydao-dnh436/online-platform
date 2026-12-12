package com.project.online_platform.course.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.repository.LessonRepository;
import com.project.online_platform.course.repository.SectionRepository;

/**
 * The single rule for "this course has enough content to be visible to learners": at least one chapter and at
 * least one lesson that carries material.
 * <p>
 * It is shared by the owner's publish ({@link CourseService#changeVisibility}) and the administrator's restore
 * ({@link CourseApiAdapter#changeVisibilityByAdmin}), so the two paths can never drift apart: an administrator
 * cannot restore a course the owner could not have published. Go equivalent: one exported predicate function
 * that both HTTP handlers call, instead of each handler keeping its own copy of the check.
 * <p>
 * The counts are read through the current transaction, so callers that already hold the course row lock
 * ({@code SELECT ... FOR UPDATE}) see content changes of other writers only after those writers committed.
 */
@Component
public class CoursePublishPolicy {

    private final SectionRepository sections;
    private final LessonRepository lessons;

    public CoursePublishPolicy(SectionRepository sections, LessonRepository lessons) {
        this.sections = sections;
        this.lessons = lessons;
    }

    /** True when the course has at least one chapter and at least one lesson with material. */
    public boolean isPublishable(UUID courseId) {
        return sections.countByCourseId(courseId) > 0 && lessons.countWithMaterialByCourseId(courseId) > 0;
    }
}

package com.project.online_platform.admin.service;

import java.time.Clock;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.admin.AdminEvents;
import com.project.online_platform.admin.dto.ChangeCourseVisibilityRequest.Visibility;
import com.project.online_platform.admin.exception.AdminErrors;
import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;

/** UC-ADM-02 Moderate courses (FR-ADM-03 list and search all courses, FR-ADM-04 hide and restore). */
@Service
public class CourseModerationService {

    private static final Set<String> VISIBILITIES = Set.of("DRAFT", "PUBLISHED", "HIDDEN", "ARCHIVED");

    private final CourseApi courseApi;
    private final AuditLogService auditLog;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public CourseModerationService(CourseApi courseApi, AuditLogService auditLog, ApplicationEventPublisher events,
            Clock clock) {
        this.courseApi = courseApi;
        this.auditLog = auditLog;
        this.events = events;
        this.clock = clock;
    }

    /** FR-ADM-03: every course, whatever its visibility. */
    @Transactional(readOnly = true)
    public Page<CourseRef> search(String query, String visibility, Pageable pageable) {
        String v = visibility == null || visibility.isBlank() ? null : visibility.trim().toUpperCase();
        if (v != null && !VISIBILITIES.contains(v)) {
            throw AdminErrors.invalidFilter("visibility", "must be DRAFT, PUBLISHED, HIDDEN or ARCHIVED");
        }
        return courseApi.searchCourses(query == null || query.isBlank() ? null : query.trim(), v, pageable);
    }

    /**
     * FR-ADM-04. Hide: from DRAFT or PUBLISHED. Restore: only HIDDEN back to PUBLISHED.
     * Idempotent when the course already has the requested visibility.
     */
    @Transactional
    public CourseRef changeVisibility(UUID adminId, UUID courseId, Visibility target, String reason) {
        CourseRef course = courseApi.findCourse(courseId).orElseThrow(AdminErrors::courseNotFound);
        String current = course.visibility();
        if (current.equals(target.name())) {
            return course;
        }
        boolean allowed = target == Visibility.HIDDEN
                ? ("PUBLISHED".equals(current) || "DRAFT".equals(current))
                : CourseRef.HIDDEN.equals(current);
        if (!allowed) {
            throw AdminErrors.invalidVisibilityChange(current, target.name());
        }
        CourseRef updated = courseApi.changeVisibilityByAdmin(courseId, target.name());
        auditLog.record(adminId, target == Visibility.HIDDEN ? "COURSE_HIDDEN" : "COURSE_RESTORED", "COURSE",
                courseId.toString(), reason, Map.of("before", current, "after", updated.visibility()));
        if (target == Visibility.HIDDEN) {
            events.publishEvent(new AdminEvents.CourseHiddenByAdmin(courseId, course.ownerId(), adminId, reason,
                    clock.instant()));
        }
        return updated;
    }
}

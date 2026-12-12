package com.project.online_platform.admin.service;

import java.time.Clock;
import java.util.Locale;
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
import com.project.online_platform.course.VisibilityChange;

/** UC-ADM-02 Moderate courses (FR-ADM-03 list and search all courses, FR-ADM-04 hide and restore). */
@Service
public class CourseModerationService {

    private static final Set<String> VISIBILITIES = Set.of("DRAFT", "PUBLISHED", "HIDDEN");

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
    public Page<CourseRef> search(String query, String status, Pageable pageable) {
        String v = status == null || status.isBlank() ? null : status.trim().toUpperCase(Locale.ROOT);
        if (v != null && !VISIBILITIES.contains(v)) {
            throw AdminErrors.invalidFilter("status", "must be DRAFT, PUBLISHED or HIDDEN");
        }
        return courseApi.searchCourses(query == null || query.isBlank() ? null : query.trim(), v, pageable);
    }

    /**
     * FR-ADM-04. Hide: only a PUBLISHED course. Restore: only a course an administrator hid, and only while it
     * still has publishable content. The transition rules live in the Course module, which decides them on the
     * locked course row; this method trusts that result instead of reading the visibility first.
     * <p>
     * Idempotent: when the course already has the requested visibility the Course module reports
     * {@code changed == false}, and nothing is audited or announced. The audit entry and the event are written only
     * for a change this call really made, inside the same transaction as the change (NFR-REL-03), so two
     * administrators hiding the same course at once produce one entry and one event, not two.
     */
    @Transactional
    public CourseRef changeVisibility(UUID adminId, UUID courseId, Visibility target, String reason) {
        if (target == null) {
            throw AdminErrors.invalidFilter("visibility", "is required");
        }
        VisibilityChange result = courseApi.changeVisibilityByAdmin(courseId, target.name());
        CourseRef course = result.course();
        if (!result.changed()) {
            return course;
        }
        // Only HIDDEN <-> PUBLISHED is allowed, so the previous state follows from the requested one.
        String before = target == Visibility.HIDDEN ? CourseRef.PUBLISHED : CourseRef.HIDDEN;
        auditLog.record(adminId, target == Visibility.HIDDEN ? "COURSE_HIDDEN" : "COURSE_RESTORED", "COURSE",
                courseId, reason, Map.of("before", before, "after", course.visibility()));
        if (target == Visibility.HIDDEN) {
            events.publishEvent(new AdminEvents.CourseHiddenByAdmin(courseId, course.ownerId(), adminId, reason,
                    clock.instant()));
        }
        return course;
    }
}

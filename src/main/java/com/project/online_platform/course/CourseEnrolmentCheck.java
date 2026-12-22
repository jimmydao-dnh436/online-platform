package com.project.online_platform.course;

import java.util.UUID;

/**
 * What the Course module has to know about enrolments. The Course module declares it and the Learning module
 * implements it, because Learning already depends on Course and the reverse dependency would be a cycle.
 * Go equivalent: an interface declared by the consumer package and satisfied by the provider.
 */
public interface CourseEnrolmentCheck {

    /** True when the user has an enrolment in the course that is not DROPPED (ACTIVE or COMPLETED). */
    boolean isEnrolled(UUID courseId, UUID userId);
}

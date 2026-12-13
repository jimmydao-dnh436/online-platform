package com.project.online_platform.assessment.service;

import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.shared.error.ApiException;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.shared.security.rbac.RoleCode;

/**
 * Course-level permission checks of the Assessment services (Go: a small authorization helper used by several
 * handlers). Roles come from the Course module, enrolment from the Learning module, the decision from the RBAC matrix.
 */
@Component
public class AssessmentAccess {

    private final CourseApi courseApi;
    private final LearningApi learningApi;
    private final AccessPolicy accessPolicy;

    public AssessmentAccess(CourseApi courseApi, LearningApi learningApi, AccessPolicy accessPolicy) {
        this.courseApi = courseApi;
        this.learningApi = learningApi;
        this.accessPolicy = accessPolicy;
    }

    /** The caller must hold {@code permission} through a course role (author or grader actions). */
    public void requireCourse(UUID courseId, UUID userId, Permission permission) {
        CourseRoles roles = courseApi.courseRolesOf(courseId, userId);
        if (!accessPolicy.allows(roles, permission)) {
            throw forbidden();
        }
    }

    /** The caller must hold {@code permission} as a course role or as an enrolled student (taking actions). */
    public void requireStudent(UUID courseId, UUID userId, Permission permission) {
        CourseRoles roles = courseApi.courseRolesOf(courseId, userId);
        Set<RoleCode> extraRoles = learningApi.isEnrolled(userId, courseId) ? Set.of(RoleCode.STUDENT) : Set.of();
        if (!accessPolicy.allows(roles, extraRoles, permission)) {
            throw forbidden();
        }
    }

    private static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "ASSESSMENT_FORBIDDEN",
                "You do not have permission to perform this action on this assessment");
    }
}

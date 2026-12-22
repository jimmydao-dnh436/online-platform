package com.project.online_platform.course.service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.CourseEnrolmentCheck;
import com.project.online_platform.course.dto.request.AddCourseTeamMemberRequest;
import com.project.online_platform.course.dto.request.UpdateCourseTeamMemberRequest;
import com.project.online_platform.course.dto.response.CourseTeamMemberResponse;
import com.project.online_platform.course.dto.response.CourseTeamResponse;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseTeamMember;
import com.project.online_platform.course.exception.ConstraintViolations;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.user.UserApi;
import com.project.online_platform.user.UserSummary;

/**
 * FR-CRS-14 (proposed UC-CRS-08): the owner manages the teaching assistants of one course.
 * The owner is never stored in {@code course_team_members}; it remains in {@code courses.instructor_id}.
 */
@Service
public class CourseTeamService {

    private static final int DEFAULT_MAX_MEMBERS = 20;
    /** Name of the unique constraint on {@code course_team_members (course_id, user_id)} (migration V3). */
    private static final String MEMBER_CONSTRAINT = "uk_course_team_member";

    private final CourseTeamMemberRepository members;
    private final CourseAccess courseAccess;
    /** Public contract of the User module: finds the account, checks it is usable and names it. */
    private final UserApi userApi;
    private final CourseEnrolmentCheck enrolments;
    private final int maxMembers;

    public CourseTeamService(CourseTeamMemberRepository members, CourseAccess courseAccess, UserApi userApi,
            CourseEnrolmentCheck enrolments, @Value("${app.course.team.max-members:20}") int maxMembers) {
        this.members = members;
        this.courseAccess = courseAccess;
        this.userApi = userApi;
        this.enrolments = enrolments;
        this.maxMembers = maxMembers < 1 ? DEFAULT_MAX_MEMBERS : maxMembers;
    }

    @Transactional(readOnly = true)
    public CourseTeamResponse list(UUID ownerId, UUID courseId) {
        // A read: no row lock needed.
        Course course = courseAccess.requirePermission(courseId, ownerId, Permission.COURSE_TEAM_MANAGE);
        List<CourseTeamMember> rows = members.findByCourseIdOrderByAddedAtAsc(courseId);
        // One lookup for the whole team.
        Map<UUID, UserSummary> accounts = userApi.summaries(rows.stream().map(CourseTeamMember::getUserId).toList());
        List<CourseTeamMemberResponse> result = rows.stream()
                .map(member -> toResponse(member, accounts.get(member.getUserId())))
                .toList();
        return new CourseTeamResponse(courseId, course.getInstructorId(), result);
    }

    @Transactional
    public CourseTeamMemberResponse add(UUID ownerId, UUID courseId, AddCourseTeamMemberRequest request) {
        // Lock the course row so "count the members, then insert" is serialized per course; without the lock two
        // requests could both see one free place and both insert.
        Course course = courseAccess.requirePermissionForUpdate(courseId, ownerId,
                Permission.COURSE_TEAM_MANAGE);
        String email = blankToNull(request == null ? null : request.email());
        String username = blankToNull(request == null ? null : request.username());
        if (request == null || Stream.of(request.userId(), email, username).filter(Objects::nonNull).count() != 1) {
            throw CourseErrors.invalidField("userId", "send exactly one of userId, email or username");
        }
        // The field that named the account is the one an error points at.
        String field = request.userId() != null ? "userId" : email != null ? "email" : "username";
        // An unknown email or username gets the same answer as a locked account.
        UUID userId = request.userId() != null ? request.userId()
                : userApi.findUserId(email, username)
                        .orElseThrow(() -> CourseErrors.teamUserNotAvailable(field));
        if (course.getInstructorId().equals(userId)) {
            throw CourseErrors.cannotAddOwner();
        }
        if (members.existsByCourseIdAndUserId(courseId, userId)) {
            throw CourseErrors.teamMemberExists();
        }
        // Only a live ACTIVE account can be added. The check runs before the limit check, so a rejected account
        // never reports "team is full", and after the owner/duplicate checks, which need no User lookup.
        if (!userApi.isActive(userId)) {
            throw CourseErrors.teamUserNotAvailable(field);
        }
        // An enrolment takes a shared lock on the course, so it cannot slip in between this check and the commit.
        if (enrolments.isEnrolled(courseId, userId)) {
            throw CourseErrors.teamUserEnrolled();
        }
        if (members.countByCourseId(courseId) >= maxMembers) {
            throw CourseErrors.teamLimitReached(maxMembers);
        }

        CourseTeamMember member = new CourseTeamMember(courseId, userId,
                Boolean.TRUE.equals(request.canGrade()), ownerId);
        try {
            return named(members.saveAndFlush(member));
        } catch (DataIntegrityViolationException ex) {
            // Only the (course, user) unique key means "already a member". A foreign key (user or course
            // vanished) or any other constraint is a different failure and must not be reported as a duplicate.
            if (ConstraintViolations.isUniqueViolationOf(ex, MEMBER_CONSTRAINT)) {
                throw CourseErrors.teamMemberExists();
            }
            throw ex;
        }
    }

    @Transactional
    public CourseTeamMemberResponse updateGrading(UUID ownerId, UUID courseId, UUID userId,
            UpdateCourseTeamMemberRequest request) {
        // Same lock as add(), so a grading change is ordered against concurrent adds and removals.
        Course course = courseAccess.requirePermissionForUpdate(courseId, ownerId,
                Permission.COURSE_TEAM_MANAGE);
        if (request == null || request.canGrade() == null) {
            throw CourseErrors.invalidField("canGrade", "is required");
        }
        if (course.getInstructorId().equals(userId)) {
            throw CourseErrors.cannotChangeOwnerPermission();
        }
        CourseTeamMember member = members.findByCourseIdAndUserId(courseId, userId)
                .orElseThrow(() -> CourseErrors.teamMemberNotFound(userId));
        member.setCanGrade(request.canGrade());
        return named(members.save(member));
    }

    @Transactional
    public void remove(UUID ownerId, UUID courseId, UUID userId) {
        // Same lock as add(): a removal frees a place only after a running add has finished counting.
        Course course = courseAccess.requirePermissionForUpdate(courseId, ownerId,
                Permission.COURSE_TEAM_MANAGE);
        if (course.getInstructorId().equals(userId)) {
            throw CourseErrors.cannotRemoveOwner();
        }
        CourseTeamMember member = members.findByCourseIdAndUserId(courseId, userId)
                .orElseThrow(() -> CourseErrors.teamMemberNotFound(userId));
        members.delete(member);
    }

    private CourseTeamMemberResponse named(CourseTeamMember member) {
        return toResponse(member, userApi.summaries(List.of(member.getUserId())).get(member.getUserId()));
    }

    private static CourseTeamMemberResponse toResponse(CourseTeamMember member, UserSummary account) {
        return new CourseTeamMemberResponse(member.getUserId(), member.isCanGrade(),
                member.getAddedBy(), member.getAddedAt(), account == null ? null : account.displayName(),
                account == null ? null : account.username());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}

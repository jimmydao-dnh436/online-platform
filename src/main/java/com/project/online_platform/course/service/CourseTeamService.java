package com.project.online_platform.course.service;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.dto.request.AddCourseTeamMemberRequest;
import com.project.online_platform.course.dto.request.UpdateCourseTeamMemberRequest;
import com.project.online_platform.course.dto.response.CourseTeamMemberResponse;
import com.project.online_platform.course.dto.response.CourseTeamResponse;
import com.project.online_platform.course.entity.Course;
import com.project.online_platform.course.entity.CourseTeamMember;
import com.project.online_platform.course.exception.ConstraintViolations;
import com.project.online_platform.course.exception.CourseErrors;
import com.project.online_platform.course.repository.CourseTeamMemberRepository;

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
    private final int maxMembers;

    public CourseTeamService(CourseTeamMemberRepository members, CourseAccess courseAccess,
            @Value("${app.course.team.max-members:20}") int maxMembers) {
        this.members = members;
        this.courseAccess = courseAccess;
        this.maxMembers = maxMembers < 1 ? DEFAULT_MAX_MEMBERS : maxMembers;
    }

    @Transactional(readOnly = true)
    public CourseTeamResponse list(UUID ownerId, UUID courseId) {
        Course course = courseAccess.requireOwned(courseId, ownerId);
        List<CourseTeamMemberResponse> result = members.findByCourseIdOrderByAddedAtAsc(courseId).stream()
                .map(this::toResponse)
                .toList();
        return new CourseTeamResponse(courseId, course.getInstructorId(), result);
    }

    @Transactional
    public CourseTeamMemberResponse add(UUID ownerId, UUID courseId, AddCourseTeamMemberRequest request) {
        Course course = courseAccess.requireOwned(courseId, ownerId);
        if (request == null || request.userId() == null) {
            throw CourseErrors.invalidField("userId", "User is required");
        }
        if (course.getInstructorId().equals(request.userId())) {
            throw CourseErrors.cannotAddOwner();
        }
        if (members.existsByCourseIdAndUserId(courseId, request.userId())) {
            throw CourseErrors.teamMemberExists();
        }
        if (members.countByCourseId(courseId) >= maxMembers) {
            throw CourseErrors.teamLimitReached(maxMembers);
        }

        CourseTeamMember member = new CourseTeamMember(courseId, request.userId(),
                Boolean.TRUE.equals(request.canGrade()), ownerId);
        try {
            return toResponse(members.saveAndFlush(member));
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
        Course course = courseAccess.requireOwned(courseId, ownerId);
        if (request == null || request.canGrade() == null) {
            throw CourseErrors.invalidField("canGrade", "is required");
        }
        if (course.getInstructorId().equals(userId)) {
            throw CourseErrors.cannotChangeOwnerPermission();
        }
        CourseTeamMember member = members.findByCourseIdAndUserId(courseId, userId)
                .orElseThrow(() -> CourseErrors.teamMemberNotFound(userId));
        member.setCanGrade(request.canGrade());
        return toResponse(members.save(member));
    }

    @Transactional
    public void remove(UUID ownerId, UUID courseId, UUID userId) {
        Course course = courseAccess.requireOwned(courseId, ownerId);
        if (course.getInstructorId().equals(userId)) {
            throw CourseErrors.cannotRemoveOwner();
        }
        CourseTeamMember member = members.findByCourseIdAndUserId(courseId, userId)
                .orElseThrow(() -> CourseErrors.teamMemberNotFound(userId));
        members.delete(member);
    }

    private CourseTeamMemberResponse toResponse(CourseTeamMember member) {
        return new CourseTeamMemberResponse(member.getUserId(), member.isCanGrade(),
                member.getAddedBy(), member.getAddedAt(), null, null);
    }
}

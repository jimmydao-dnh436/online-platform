package com.project.online_platform.course.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.course.entity.CourseTeamMember;

public interface CourseTeamMemberRepository extends JpaRepository<CourseTeamMember, UUID> {

    boolean existsByCourseIdAndUserId(UUID courseId, UUID userId);

    boolean existsByCourseIdAndUserIdAndCanGradeTrue(UUID courseId, UUID userId);

    Optional<CourseTeamMember> findByCourseIdAndUserId(UUID courseId, UUID userId);

    List<CourseTeamMember> findByCourseIdOrderByAddedAtAsc(UUID courseId);

    long countByCourseId(UUID courseId);

    /** The memberships of one user, newest first. */
    Page<CourseTeamMember> findByUserIdOrderByAddedAtDescIdDesc(UUID userId, Pageable pageable);
}

package com.project.online_platform.assessment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentStatus;

import jakarta.persistence.LockModeType;

public interface AssessmentRepository extends JpaRepository<AssessmentEntity, UUID> {

    List<AssessmentEntity> findByCourseIdOrderByCreatedAtDesc(UUID courseId);

    Page<AssessmentEntity> findByCourseId(UUID courseId, Pageable pageable);

    Page<AssessmentEntity> findByCourseIdAndLessonId(UUID courseId, UUID lessonId, Pageable pageable);

    Page<AssessmentEntity> findByCourseIdAndStatus(UUID courseId, AssessmentStatus status, Pageable pageable);

    Page<AssessmentEntity> findByCourseIdAndLessonIdAndStatus(
            UUID courseId, UUID lessonId, AssessmentStatus status, Pageable pageable);

    /**
     * The course of an assessment, read without loading or locking the assessment: permission is checked with it BEFORE
     * the row lock, and the locked read that follows is then the first load of the entity.
     */
    @Query("SELECT a.courseId FROM AssessmentEntity a WHERE a.id = :id")
    Optional<UUID> findCourseIdById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM AssessmentEntity a WHERE a.id = :id")
    Optional<AssessmentEntity> findByIdForUpdate(@Param("id") UUID id);

}
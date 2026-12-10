package com.project.online_platform.assessment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AttemptStatus;

public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttemptEntity, UUID> {
    long countByAssessmentIdAndStudentId(UUID assessmentId, UUID studentId);
    List<AssessmentAttemptEntity> findByAssessmentIdAndStudentIdOrderByStartedAtDesc(UUID assessmentId, UUID studentId);
    Optional<AssessmentAttemptEntity> findFirstByAssessmentIdAndStudentIdAndStatusOrderByStartedAtDesc(
            UUID assessmentId, UUID studentId, AttemptStatus status);
    boolean existsByAssessmentIdAndStatus(UUID assessmentId, AttemptStatus status);
    Optional<AssessmentAttemptEntity> findByStudentIdAndLocalAttemptId(UUID studentId, UUID localAttemptId);

    Page<AssessmentAttemptEntity> findByAssessmentId(UUID assessmentId, Pageable pageable);
    Page<AssessmentAttemptEntity> findByAssessmentIdAndStatus(UUID assessmentId, AttemptStatus status, Pageable pageable);
}
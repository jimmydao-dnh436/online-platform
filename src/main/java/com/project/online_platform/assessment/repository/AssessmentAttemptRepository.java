package com.project.online_platform.assessment.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;

public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttemptEntity, UUID> {
    long countByAssessmentIdAndStudentId(UUID assessmentId, UUID studentId);
    List<AssessmentAttemptEntity> findByAssessmentIdAndStudentIdOrderByStartedAtDesc(UUID assessmentId, UUID studentId);
}
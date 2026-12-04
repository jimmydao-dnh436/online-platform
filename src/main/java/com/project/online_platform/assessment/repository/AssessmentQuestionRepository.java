package com.project.online_platform.assessment.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.assessment.model.AssessmentQuestionEntity;

public interface AssessmentQuestionRepository extends JpaRepository<AssessmentQuestionEntity, UUID> {
    List<AssessmentQuestionEntity> findByAssessmentIdOrderByQuestionOrderAsc(UUID assessmentId);
}
package com.project.online_platform.assessment.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.assessment.model.AssessmentEntity;

public interface AssessmentRepository extends JpaRepository<AssessmentEntity, UUID> {
    List<AssessmentEntity> findByCourseIdOrderByCreatedAtDesc(UUID courseId);
}
package com.project.online_platform.assessment.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.project.online_platform.assessment.model.AttemptAnswerEntity;

public interface AttemptAnswerRepository extends JpaRepository<AttemptAnswerEntity, UUID> {
    List<AttemptAnswerEntity> findByAttemptId(UUID attemptId);
}
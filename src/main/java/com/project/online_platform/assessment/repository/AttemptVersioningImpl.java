package com.project.online_platform.assessment.repository;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.PersistenceContext;

/** Picked up by Spring Data through its name ({@code AttemptVersioning} + {@code Impl}). */
class AttemptVersioningImpl implements AttemptVersioning {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public void forceVersionIncrement(AssessmentAttemptEntity attempt) {
        entityManager.lock(attempt, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
    }
}

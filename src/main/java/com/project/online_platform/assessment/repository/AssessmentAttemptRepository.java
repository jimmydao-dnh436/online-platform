package com.project.online_platform.assessment.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AttemptStatus;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;

public interface AssessmentAttemptRepository extends JpaRepository<AssessmentAttemptEntity, UUID> {

    /**
     * The attempt for grading, locked {@code FOR NO KEY UPDATE NOWAIT}. A second grader who arrives while another
     * grading transaction is open is refused at once instead of queueing, so the later one can never overwrite the
     * earlier grade unseen. The lock also fixes the order in which grading takes row locks (attempt first, then its
     * answers), which removes the deadlock two graders could otherwise cause. The timeout hint {@code 0} is what
     * makes the lock {@code NOWAIT}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "0"))
    @Query("select a from AssessmentAttemptEntity a where a.id = :id")
    Optional<AssessmentAttemptEntity> findByIdForGrading(@Param("id") UUID id);

    /**
     * The assessment an attempt belongs to, read without loading or locking the attempt. Grading uses it to check the
     * caller's permission BEFORE it takes the row lock, so an account with no grading right cannot hold the lock and
     * make a legitimate grader fail with 409.
     */
    @Query("select a.assessmentId from AssessmentAttemptEntity a where a.id = :id")
    Optional<UUID> findAssessmentIdById(@Param("id") UUID id);

    long countByAssessmentIdAndStudentId(UUID assessmentId, UUID studentId);

    /** Attempts that count against {@code maxAttempts}: offline practice records are history, not online attempts. */
    long countByAssessmentIdAndStudentIdAndOfflineSyncFalse(UUID assessmentId, UUID studentId);
    List<AssessmentAttemptEntity> findByAssessmentIdAndStudentIdOrderByStartedAtDesc(UUID assessmentId, UUID studentId);
    Optional<AssessmentAttemptEntity> findFirstByAssessmentIdAndStudentIdAndStatusOrderByStartedAtDesc(
            UUID assessmentId, UUID studentId, AttemptStatus status);
    boolean existsByAssessmentIdAndStatus(UUID assessmentId, AttemptStatus status);
    Optional<AssessmentAttemptEntity> findByStudentIdAndLocalAttemptId(UUID studentId, UUID localAttemptId);

    Page<AssessmentAttemptEntity> findByAssessmentId(UUID assessmentId, Pageable pageable);
    Page<AssessmentAttemptEntity> findByAssessmentIdAndStatus(UUID assessmentId, AttemptStatus status, Pageable pageable);
}
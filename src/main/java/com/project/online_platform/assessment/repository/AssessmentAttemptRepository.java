package com.project.online_platform.assessment.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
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

    /**
     * The attempt locked {@code FOR NO KEY UPDATE}, waiting if needed. Callers take it AFTER the assessment row lock
     * (the order used by start, submit and publish) so that a submit or the expiry job reads the draft only once no
     * autosave can change it any more.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AssessmentAttemptEntity a where a.id = :id")
    Optional<AssessmentAttemptEntity> findByIdForUpdate(@Param("id") UUID id);

    /**
     * Stores a draft in ONE statement: it succeeds only while the attempt is open, not past {@code cutoff} (deadline
     * plus grace, so a null deadline never expires) and still at the revision the client saw. Zero rows updated means
     * one of those conditions failed; the caller reads the row to tell which.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = "UPDATE assessment_attempts SET draft_answers = CAST(:answers AS jsonb), "
            + "draft_revision = draft_revision + 1, draft_saved_at = :now "
            + "WHERE id = :id AND status = 'IN_PROGRESS' AND draft_revision = :revision "
            + "AND (deadline_at IS NULL OR deadline_at >= :cutoff)", nativeQuery = true)
    int saveDraft(@Param("id") UUID id, @Param("revision") int revision, @Param("answers") String answersJson,
                  @Param("now") Instant now, @Param("cutoff") Instant cutoff);

    /** The draft as JSON text (null when none was saved). */
    @Query(value = "SELECT CAST(draft_answers AS text) FROM assessment_attempts WHERE id = :id", nativeQuery = true)
    Optional<String> findDraftAnswersById(@Param("id") UUID id);

    /**
     * Ids of open attempts whose deadline plus grace has passed, oldest first. GRADED assessments whose grades are
     * already published are left out: published grades are final, so the job must not add a score to them (and
     * listing them would let unprocessable rows fill every batch).
     */
    @Query(value = "SELECT a.id FROM assessment_attempts a JOIN assessments s ON s.id = a.assessment_id "
            + "WHERE a.status = 'IN_PROGRESS' AND a.deadline_at IS NOT NULL AND a.deadline_at < :cutoff "
            + "AND NOT (s.mode = 'GRADED' AND s.grades_published) ORDER BY a.deadline_at LIMIT :batch",
            nativeQuery = true)
    List<UUID> findExpiredOpenIds(@Param("cutoff") Instant cutoff, @Param("batch") int batch);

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
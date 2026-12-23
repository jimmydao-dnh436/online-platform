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

public interface AssessmentAttemptRepository
        extends JpaRepository<AssessmentAttemptEntity, UUID>, AttemptVersioning {

    String HISTORY_ROWS = "select new com.project.online_platform.assessment.repository.AttemptHistoryRow("
            + "a.id, s.id, s.title, s.courseId, s.mode, a.status, a.offlineSync, a.score, s.totalPoints, a.startedAt, "
            + "a.submittedAt, s.maxAttempts, a.deadlineAt) "
            + "from AssessmentAttemptEntity a join AssessmentEntity s on s.id = a.assessmentId";

    String HISTORY_ORDER = " order by a.startedAt desc, a.id desc";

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
     * The assessment an attempt belongs to, read without loading or locking the attempt. Submit and grading use it to
     * check the caller's permission BEFORE they take a row lock, so an account with no right never holds one.
     */
    @Query("select a.assessmentId from AssessmentAttemptEntity a where a.id = :id")
    Optional<UUID> findAssessmentIdById(@Param("id") UUID id);

    /** The learner who made an attempt, read without loading or locking it (same purpose as above). */
    @Query("select a.studentId from AssessmentAttemptEntity a where a.id = :id")
    Optional<UUID> findStudentIdById(@Param("id") UUID id);

    /** A learner's own attempts with their assessment, newest first, in one query. */
    @Query(value = HISTORY_ROWS + " where a.studentId = :studentId" + HISTORY_ORDER,
            countQuery = "select count(a) from AssessmentAttemptEntity a where a.studentId = :studentId")
    Page<AttemptHistoryRow> findHistory(@Param("studentId") UUID studentId, Pageable pageable);

    /** {@link #findHistory} limited to the assessments of one course. */
    @Query(value = HISTORY_ROWS + " where a.studentId = :studentId and s.courseId = :courseId" + HISTORY_ORDER,
            countQuery = "select count(a) from AssessmentAttemptEntity a join AssessmentEntity s "
                    + "on s.id = a.assessmentId where a.studentId = :studentId and s.courseId = :courseId")
    Page<AttemptHistoryRow> findHistoryOfCourse(@Param("studentId") UUID studentId, @Param("courseId") UUID courseId,
                                                Pageable pageable);

    /**
     * The attempt locked {@code FOR NO KEY UPDATE}, waiting if needed. Callers take it AFTER the assessment row lock
     * (the order used by start, submit and the expiry job) so that a submit or the expiry job reads the draft only once no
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
     * Ids of open attempts whose deadline plus grace has passed, oldest first, of every assessment. Served by
     * {@code idx_assessment_attempts_open_deadline}.
     */
    @Query(value = "SELECT a.id FROM assessment_attempts a "
            + "WHERE a.status = 'IN_PROGRESS' AND a.deadline_at IS NOT NULL AND a.deadline_at < :cutoff "
            + "ORDER BY a.deadline_at LIMIT :batch", nativeQuery = true)
    List<UUID> findExpiredOpenIds(@Param("cutoff") Instant cutoff, @Param("batch") int batch);

    long countByAssessmentIdAndStudentId(UUID assessmentId, UUID studentId);

    /** Attempts that count against {@code maxAttempts}: offline practice records are history, not online attempts. */
    long countByAssessmentIdAndStudentIdAndOfflineSyncFalse(UUID assessmentId, UUID studentId);
    List<AssessmentAttemptEntity> findByAssessmentIdAndStudentIdOrderByStartedAtDesc(UUID assessmentId, UUID studentId);
    Optional<AssessmentAttemptEntity> findFirstByAssessmentIdAndStudentIdAndStatusOrderByStartedAtDesc(
            UUID assessmentId, UUID studentId, AttemptStatus status);
    Optional<AssessmentAttemptEntity> findByStudentIdAndLocalAttemptId(UUID studentId, UUID localAttemptId);

    Page<AssessmentAttemptEntity> findByAssessmentId(UUID assessmentId, Pageable pageable);
    Page<AssessmentAttemptEntity> findByAssessmentIdAndStatus(UUID assessmentId, AttemptStatus status, Pageable pageable);
}
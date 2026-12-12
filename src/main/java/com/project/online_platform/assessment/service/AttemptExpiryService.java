package com.project.online_platform.assessment.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.project.online_platform.assessment.model.AssessmentAttemptEntity;
import com.project.online_platform.assessment.model.AssessmentEntity;
import com.project.online_platform.assessment.model.AssessmentMode;
import com.project.online_platform.assessment.model.AttemptStatus;
import com.project.online_platform.assessment.repository.AssessmentAttemptRepository;
import com.project.online_platform.assessment.repository.AssessmentQuestionRepository;
import com.project.online_platform.assessment.repository.AssessmentRepository;

/**
 * Closes attempts that were left open past their deadline plus grace: the saved draft is submitted and graded by the
 * same rule as a student's submit ({@link AttemptScorer}), so a student who lost the connection keeps what was
 * autosaved and the instructor can grade the attempt. Go equivalent: a cron goroutine that processes work in small
 * transactions.
 * <p>
 * Safe to run twice at once (two instances, or the job racing a submit or publish): every attempt is processed in its
 * own transaction that takes the assessment row lock first and the attempt row lock second, like submit and
 * publishGrades, and then re-checks that the attempt is still open and expired. The loser finds it closed and skips it.
 */
@Service
public class AttemptExpiryService {

    private static final Logger log = LoggerFactory.getLogger(AttemptExpiryService.class);
    private static final int BATCH_SIZE = 100;

    private final AssessmentRepository assessments;
    private final AssessmentQuestionRepository questions;
    private final AssessmentAttemptRepository attempts;
    private final AttemptScorer scorer;
    private final AttemptDraftService drafts;
    private final AttemptDeadlinePolicy deadlines;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final boolean enabled;

    public AttemptExpiryService(AssessmentRepository assessments, AssessmentQuestionRepository questions,
                                AssessmentAttemptRepository attempts, AttemptScorer scorer, AttemptDraftService drafts,
                                AttemptDeadlinePolicy deadlines, PlatformTransactionManager transactionManager,
                                Clock clock, @Value("${app.assessment.expiry-enabled:true}") boolean enabled) {
        this.assessments = assessments;
        this.questions = questions;
        this.attempts = attempts;
        this.scorer = scorer;
        this.drafts = drafts;
        this.deadlines = deadlines;
        // The class is not @Transactional: each attempt must commit on its own, which a template makes explicit.
        this.tx = new TransactionTemplate(transactionManager);
        this.clock = clock;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${app.assessment.expiry-scan-ms:60000}",
            initialDelayString = "${app.assessment.expiry-initial-delay-ms:60000}")
    public void scheduledScan() {
        if (!enabled) {
            return;
        }
        try {
            int closed = scan();
            if (closed > 0) {
                log.info("Auto-submitted {} expired assessment attempts", closed);
            }
        } catch (RuntimeException e) {
            // A failed run must not cancel the schedule: the next run retries from the committed state.
            log.warn("Attempt expiry scan failed and will be retried at the next run", e);
        }
    }

    /** One scan; returns how many attempts this call closed. */
    public int scan() {
        Instant now = Instant.now(clock);
        int total = 0;
        while (true) {
            List<UUID> candidates = tx.execute(status -> attempts.findExpiredOpenIds(deadlines.cutoff(now), BATCH_SIZE));
            if (candidates == null || candidates.isEmpty()) {
                return total;
            }
            int closedInBatch = 0;
            for (UUID attemptId : candidates) {
                try {
                    if (Boolean.TRUE.equals(tx.execute(status -> closeIfExpired(attemptId, now)))) {
                        closedInBatch++;
                    }
                } catch (RuntimeException e) {
                    log.error("Expired attempt {} could not be auto-submitted; it is retried at the next scan",
                            attemptId, e);
                }
            }
            total += closedInBatch;
            // A batch that closed nothing (all raced away or failed) ends the scan: no endless loop on a bad row.
            if (closedInBatch == 0 || candidates.size() < BATCH_SIZE) {
                return total;
            }
        }
    }

    private boolean closeIfExpired(UUID attemptId, Instant now) {
        UUID assessmentId = attempts.findAssessmentIdById(attemptId).orElse(null);
        if (assessmentId == null) {
            return false;
        }
        AssessmentEntity assessment = assessments.findByIdForUpdate(assessmentId).orElse(null);
        AssessmentAttemptEntity attempt = attempts.findByIdForUpdate(attemptId).orElse(null);
        if (assessment == null || attempt == null) {
            return false;
        }
        // Re-check under the locks: a submit, another scan or a publication may have got here first.
        boolean published = assessment.getMode() == AssessmentMode.GRADED && assessment.isGradesPublished();
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS || !deadlines.isExpired(attempt, now) || published) {
            return false;
        }
        scorer.scoreAndStore(attempt, questions.findByAssessmentIdOrderByQuestionOrderAsc(assessmentId),
                drafts.load(attemptId), attempt.getDeadlineAt());
        attempt.setAutoSubmitted(true);
        attempts.save(attempt);
        return true;
    }
}

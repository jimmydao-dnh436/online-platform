package com.project.online_platform.learning.service;

import java.time.Clock;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.learning.dto.request.SavePositionRequest;
import com.project.online_platform.learning.dto.request.SyncOperation;
import com.project.online_platform.learning.dto.request.SyncOperationType;
import com.project.online_platform.learning.dto.response.SyncResponse.Result;
import com.project.online_platform.learning.dto.response.SyncResponse.Status;
import com.project.online_platform.learning.entity.SyncOperationEntity;
import com.project.online_platform.learning.repository.SyncOperationRepository;
import com.project.online_platform.learning.service.StudyService.PositionMode;

/**
 * The transactional unit of {@link OfflineSyncService}: one offline operation is applied and its receipt is stored in
 * the same database transaction, so the progress change and the receipt commit together or not at all (NFR-REL-05).
 * Without this, a crash between "progress committed" and "receipt committed" would leave a change that no receipt
 * explains, and the resend would apply it a second time.
 * <p>
 * This is a separate bean on purpose. Spring applies {@code @Transactional} through a proxy around the bean, so a call
 * from {@code OfflineSyncService} to this class goes through the proxy and opens the transaction, whereas a call from
 * one method to another method of the same object ({@code this.method()}) skips the proxy and no transaction starts.
 * Go equivalent: the function that runs {@code db.BeginTx ... Commit/Rollback} around the work must be the one the
 * caller invokes.
 * <p>
 * Exceptions are deliberately not caught here. {@link StudyService} is {@code @Transactional} itself and joins the
 * transaction opened below; when it throws, the shared transaction is already marked rollback-only. Catching the
 * exception in this class and then still trying to commit a receipt would fail with
 * {@code UnexpectedRollbackException}. So every failure leaves this class, the transaction rolls back cleanly, and
 * {@link OfflineSyncService} (outside any transaction) decides what to answer and what, if anything, to store.
 */
@Component
class SyncOperationExecutor {

    private final StudyService study;
    private final SyncOperationRepository receipts;
    private final Clock clock;

    SyncOperationExecutor(StudyService study, SyncOperationRepository receipts, Clock clock) {
        this.study = study;
        this.receipts = receipts;
        this.clock = clock;
    }

    /**
     * Applies the operation through {@link StudyService} and stores its APPLIED or IGNORED receipt, in one new
     * transaction (never joining a caller's, so one operation never shares its fate with the others of a batch).
     * <p>
     * {@code saveAndFlush} sends the progress changes and the receipt to the database before this method returns, so
     * a conflict (the receipt's primary key, the enrolment's version) surfaces here, inside the transaction, and
     * rolls back both together.
     *
     * @throws com.project.online_platform.shared.error.ApiException            the operation breaks a business rule; nothing was written
     * @throws org.springframework.dao.OptimisticLockingFailureException        another writer changed the enrolment; nothing was written
     * @throws org.springframework.dao.DataIntegrityViolationException          a constraint failed, typically the receipt's primary key because a
     *                                                                          concurrent request with the same (account, id) committed first;
     *                                                                          nothing was written
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    Result applyAndRecord(UUID userId, SyncOperation op, SyncOperationType type, String digest) {
        Result result = apply(userId, op, type); // StudyService joins this transaction
        receipts.saveAndFlush(new SyncOperationEntity(userId, op.operationId(), type.name(), result.status().name(),
                result.code(), digest, clock.instant()));
        return result;
    }

    /**
     * Stores the REJECTED receipt of an operation whose business rule failed. Runs in its own small transaction
     * because the transaction of {@link #applyAndRecord} was rolled back (a rejected operation must write no
     * progress), and the rejection itself still has to be remembered so that a resend answers the same code.
     *
     * @throws org.springframework.dao.DataIntegrityViolationException a concurrent request stored the receipt first
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void recordRejection(UUID userId, SyncOperation op, SyncOperationType type, String digest, String code) {
        receipts.saveAndFlush(new SyncOperationEntity(userId, op.operationId(), type.name(), Status.REJECTED.name(),
                code, digest, clock.instant()));
    }

    private Result apply(UUID userId, SyncOperation op, SyncOperationType type) {
        return switch (type) {
            case SAVE_POSITION -> {
                var res = study.savePosition(userId, op.courseId(), op.lessonId(),
                        new SavePositionRequest(op.positionSeconds(), op.positionPercent(), op.recordedAt()),
                        PositionMode.FURTHEST);
                yield new Result(op.operationId(), res.applied() ? Status.APPLIED : Status.IGNORED, null);
            }
            case COMPLETE_LESSON -> {
                study.complete(userId, op.courseId(), op.lessonId(), op.recordedAt());
                yield new Result(op.operationId(), Status.APPLIED, null);
            }
        };
    }
}

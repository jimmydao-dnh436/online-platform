package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.dto.request.SyncOperation;
import com.project.online_platform.learning.dto.request.SyncOperationType;
import com.project.online_platform.learning.dto.response.SyncResponse.Result;
import com.project.online_platform.learning.dto.response.SyncResponse.Status;
import com.project.online_platform.learning.entity.SyncOperationEntity;
import com.project.online_platform.learning.entity.SyncOperationKey;
import com.project.online_platform.shared.error.ApiException;

/**
 * OFF-02: the contract of the transactional unit in isolation. Here it is called directly, so there is no Spring proxy
 * and no real transaction; what these tests pin down is what the method does and, above all, what it does NOT catch:
 * if it swallowed an exception and went on to store a receipt, the real transaction (already marked rollback-only by
 * {@link StudyService}) would fail on commit with {@code UnexpectedRollbackException}. The transaction itself is
 * proven on PostgreSQL in {@code SyncAtomicityPostgresTest}.
 */
class SyncOperationExecutorTest {

    private static final Instant NOW = LearningTestStore.NOW;
    private final LearningTestStore s = new LearningTestStore();
    private SyncOperationExecutor executor;

    @BeforeEach
    void setUp() {
        LearningSettings settings = new LearningSettings(true, 90);
        LearningContextLoader loader = new LearningContextLoader(s.enrolments, s.progress, s.courseApi, settings, s.policy);
        new EnrolmentService(s.enrolments, loader, s.calculator, s.courseApi, s.publisher, s.clock).enrol(s.learner,
                false, s.course);
        StudyService study = new StudyService(loader, s.progress, s.courseApi, settings, s.publisher, s.clock);
        executor = new SyncOperationExecutor(study, s.syncOperations, s.clock);
    }

    private SyncOperation position(UUID id, Integer seconds) {
        return new SyncOperation(id, SyncOperationType.SAVE_POSITION.name(), s.course, s.l1Video, seconds, null,
                NOW.minusSeconds(10));
    }

    private SyncOperation lockedCompletion(UUID id) {
        return new SyncOperation(id, SyncOperationType.COMPLETE_LESSON.name(), s.course, s.l4Text, null, null,
                NOW.minusSeconds(10));
    }

    @Test
    void anAppliedOperationStoresItsReceiptWithTheDigestAndTheClockTime() {
        UUID id = UUID.randomUUID();
        SyncOperation op = position(id, 100);

        Result res = executor.applyAndRecord(s.learner, op, SyncOperationType.SAVE_POSITION, "d".repeat(64));

        assertEquals(Status.APPLIED, res.status());
        SyncOperationEntity receipt = s.syncRows.get(new SyncOperationKey(s.learner, id));
        assertEquals("APPLIED", receipt.getResult());
        assertNull(receipt.getCode());
        assertEquals("d".repeat(64), receipt.getPayloadDigest());
        assertEquals(NOW, receipt.getProcessedAt());
        assertEquals("SAVE_POSITION", receipt.getType());
    }

    @Test
    void anIgnoredOperationStoresAnIgnoredReceipt() {
        executor.applyAndRecord(s.learner, position(UUID.randomUUID(), 400), SyncOperationType.SAVE_POSITION, "a".repeat(64));
        UUID id = UUID.randomUUID();

        Result res = executor.applyAndRecord(s.learner, position(id, 100), SyncOperationType.SAVE_POSITION, "b".repeat(64));

        assertEquals(Status.IGNORED, res.status());
        assertEquals("IGNORED", s.syncRows.get(new SyncOperationKey(s.learner, id)).getResult());
    }

    @Test
    void aBusinessRuleFailureEscapesAndStoresNoReceiptItself() {
        UUID id = UUID.randomUUID();

        ApiException ex = assertThrows(ApiException.class, () -> executor.applyAndRecord(s.learner, lockedCompletion(id),
                SyncOperationType.COMPLETE_LESSON, "c".repeat(64)));

        assertEquals("LESSON_LOCKED", ex.getCode());
        verify(s.syncOperations, never()).saveAndFlush(any()); // the rejection is stored by recordRejection, later
        assertFalse(s.syncRows.containsKey(new SyncOperationKey(s.learner, id)));
    }

    @Test
    void aReceiptThatCannotBeStoredEscapesSoTheWholeTransactionRollsBack() {
        doThrow(new DataIntegrityViolationException("duplicate key value violates sync_operations_pkey"))
                .when(s.syncOperations).saveAndFlush(any());

        assertThrows(DataIntegrityViolationException.class, () -> executor.applyAndRecord(s.learner,
                position(UUID.randomUUID(), 100), SyncOperationType.SAVE_POSITION, "e".repeat(64)));
    }

    @Test
    void anOptimisticLockFailureEscapesWithoutAReceipt() {
        doThrow(new OptimisticLockingFailureException("enrolment version")).when(s.syncOperations).saveAndFlush(any());

        assertThrows(OptimisticLockingFailureException.class, () -> executor.applyAndRecord(s.learner,
                position(UUID.randomUUID(), 100), SyncOperationType.SAVE_POSITION, "e".repeat(64)));
        assertEquals(0, s.syncRows.size());
    }

    @Test
    void aRejectionIsStoredAsRejectedWithItsCodeAndDigest() {
        UUID id = UUID.randomUUID();

        executor.recordRejection(s.learner, lockedCompletion(id), SyncOperationType.COMPLETE_LESSON, "f".repeat(64),
                "LESSON_LOCKED");

        SyncOperationEntity receipt = s.syncRows.get(new SyncOperationKey(s.learner, id));
        assertEquals("REJECTED", receipt.getResult());
        assertEquals("LESSON_LOCKED", receipt.getCode());
        assertEquals("f".repeat(64), receipt.getPayloadDigest());
        assertEquals("COMPLETE_LESSON", receipt.getType());
        assertEquals(NOW, receipt.getProcessedAt());
        assertEquals(0, s.progressRows.size()); // a rejection writes no progress
    }
}

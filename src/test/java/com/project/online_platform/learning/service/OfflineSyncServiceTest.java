package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;

import com.project.online_platform.learning.LearningEvents.LessonCompleted;
import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.dto.request.SyncOperation;
import com.project.online_platform.learning.dto.request.SyncOperationType;
import com.project.online_platform.learning.dto.response.SyncResponse.Result;
import com.project.online_platform.learning.dto.response.SyncResponse.Status;
import com.project.online_platform.learning.entity.SyncOperationEntity;
import com.project.online_platform.learning.entity.SyncOperationKey;
import com.project.online_platform.shared.error.ApiException;

/**
 * UC-OFF-06 Synchronise offline work: FR-OFF-09, FR-OFF-12, BR-OFF-02, BR-OFF-04, and OFF-01 (receipts scoped by
 * account and payload digest).
 */
class OfflineSyncServiceTest {

    private static final Instant NOW = LearningTestStore.NOW;
    private final LearningTestStore s = new LearningTestStore();
    private OfflineSyncService sync;
    private StudyService study;
    private EnrolmentService enrolmentService;

    @BeforeEach
    void setUp() {
        LearningSettings settings = new LearningSettings(true, 90); // strict order makes the ordering visible
        LearningContextLoader loader = new LearningContextLoader(s.enrolments, s.progress, s.courseApi, settings, s.policy);
        enrolmentService = new EnrolmentService(s.enrolments, loader, s.calculator, s.courseApi, s.publisher, s.clock);
        enrolmentService.enrol(s.learner, false, s.course);
        study = new StudyService(loader, s.progress, s.courseApi, settings, s.publisher, s.clock);
        sync = syncServiceOver(study);
    }

    /** The service as the application wires it: the executor applies and stores receipts through the same StudyService. */
    private OfflineSyncService syncServiceOver(StudyService studyService) {
        return new OfflineSyncService(studyService, s.syncOperations,
                new SyncOperationExecutor(studyService, s.syncOperations, s.clock));
    }

    private SyncOperation position(UUID id, UUID lesson, Integer sec, Integer pct, Instant at) {
        return new SyncOperation(id, SyncOperationType.SAVE_POSITION.name(), s.course, lesson, sec, pct, at);
    }

    private SyncOperation complete(UUID id, UUID lesson, Instant at) {
        return new SyncOperation(id, SyncOperationType.COMPLETE_LESSON.name(), s.course, lesson, null, null, at);
    }

    private static List<Status> statuses(List<Result> results) {
        return results.stream().map(Result::status).toList();
    }

    @Test
    void appliedInDeviceTimeOrderAnsweredInRequestOrder() {
        UUID watch = UUID.randomUUID();
        UUID text = UUID.randomUUID();
        // sent in the wrong order: completing lesson 2 only works after lesson 1 (video) was watched
        var res = sync.sync(s.learner, List.of(complete(text, s.l2Text, NOW.minusSeconds(10)),
                position(watch, s.l1Video, 600, null, NOW.minusSeconds(20))));
        assertEquals(List.of(Status.APPLIED, Status.APPLIED), statuses(res.results()));
        assertEquals(text, res.results().get(0).operationId());
        assertEquals(50, res.progress().get(0).percent());
    }

    @Test
    void eachOperationTakesEffectOnce() {
        UUID id = UUID.randomUUID();
        var first = sync.sync(s.learner, List.of(position(id, s.l1Video, 100, null, NOW), position(id, s.l1Video, 100, null, NOW)));
        assertEquals(List.of(Status.APPLIED, Status.DUPLICATE), statuses(first.results()));
        var resend = sync.sync(s.learner, List.of(position(id, s.l1Video, 100, null, NOW)));
        assertEquals(Status.DUPLICATE, resend.results().get(0).status());
    }

    @Test
    void furthestPositionWins() {
        sync.sync(s.learner, List.of(position(UUID.randomUUID(), s.l1Video, 400, null, NOW.minusSeconds(60))));
        var res = sync.sync(s.learner, List.of(position(UUID.randomUUID(), s.l1Video, 100, null, NOW.minusSeconds(10))));
        assertEquals(Status.IGNORED, res.results().get(0).status());
        assertEquals(400, study.openLesson(s.learner, s.course, s.l1Video).positionSeconds());
    }

    @Test
    void aRejectedOperationDoesNotStopTheOthers() {
        var res = sync.sync(s.learner, List.of(
                complete(UUID.randomUUID(), s.l4Text, NOW.minusSeconds(30)),      // locked: lessons 1-3 not done
                position(UUID.randomUUID(), s.l1Video, 50, null, NOW.minusSeconds(20))));
        assertEquals(List.of(Status.REJECTED, Status.APPLIED), statuses(res.results()));
        assertEquals("LESSON_LOCKED", res.results().get(0).code());
    }

    @Test
    void aResentOperationRepeatsItsFirstOutcome() {
        UUID locked = UUID.randomUUID();
        sync.sync(s.learner, List.of(complete(locked, s.l4Text, NOW.minusSeconds(30)))); // rejected: LESSON_LOCKED
        Result again = sync.sync(s.learner, List.of(complete(locked, s.l4Text, NOW.minusSeconds(30)))).results().get(0);
        assertEquals(Status.DUPLICATE, again.status());
        assertEquals(Status.REJECTED, again.previousStatus());
        assertEquals("LESSON_LOCKED", again.code());

        UUID done = UUID.randomUUID();
        sync.sync(s.learner, List.of(position(done, s.l1Video, 100, null, NOW)));
        assertEquals(Status.APPLIED,
                sync.sync(s.learner, List.of(position(done, s.l1Video, 100, null, NOW))).results().get(0).previousStatus());
    }

    @Test
    void anInvalidOperationIsRejectedAloneAndNotStored() {
        UUID bad = UUID.randomUUID();
        var res = sync.sync(s.learner, List.of(
                position(bad, s.l1Video, null, null, NOW.minusSeconds(20)),   // no position at all
                position(UUID.randomUUID(), s.l1Video, 50, null, NOW.minusSeconds(10))));
        assertEquals(List.of(Status.REJECTED, Status.APPLIED), statuses(res.results()));
        assertEquals("VALIDATION_ERROR", res.results().get(0).code());
        assertFalse(s.syncRows.containsKey(bad), "an invalid operation is checked again when it is sent again");
        assertEquals("VALIDATION_ERROR", sync.sync(s.learner,
                List.of(new SyncOperation(UUID.randomUUID(), "DELETE_EVERYTHING", s.course, s.l1Video, null, null, NOW)))
                .results().get(0).code());
    }

    @Test
    void atMostOneHundredOperations() {
        List<SyncOperation> ops = new ArrayList<>();
        for (int i = 0; i <= OfflineSyncService.MAX_OPERATIONS; i++) {
            ops.add(position(UUID.randomUUID(), s.l1Video, i, null, NOW));
        }
        assertEquals("SYNC_BATCH_TOO_LARGE", assertThrows(ApiException.class, () -> sync.sync(s.learner, ops)).getCode());
    }

    // ------------------------------------------------------------------ OFF-01 helpers

    private SyncOperationKey keyOf(UUID user, UUID operationId) {
        return new SyncOperationKey(user, operationId);
    }

    private static String digestOf(SyncOperation op) {
        return SyncPayloadDigest.digest(op, SyncOperationType.valueOf(op.type()));
    }

    /** Watches the whole video so that lesson 2 opens and lesson 1 is completed (this publishes one event). */
    private void watchLessonOne() {
        sync.sync(s.learner, List.of(position(UUID.randomUUID(), s.l1Video, 600, null, NOW.minusSeconds(100))));
    }

    private Result only(UUID user, SyncOperation op) {
        return sync.sync(user, List.of(op)).results().get(0);
    }

    private static void assertReused(Result r) {
        assertEquals(Status.REJECTED, r.status());
        assertEquals("OPERATION_ID_REUSED", r.code());
        assertNull(r.previousStatus());
    }

    private static void assertDuplicateOf(Status previous, String code, Result r) {
        assertEquals(Status.DUPLICATE, r.status());
        assertEquals(previous, r.previousStatus());
        assertEquals(code, r.code());
    }

    private SyncOperationEntity receiptWith(UUID user, SyncOperation op, String result, String code, String digest) {
        return new SyncOperationEntity(user, op.operationId(), op.type(), result, code, digest, NOW);
    }

    // ------------------------------------------------------------------ AC1: exact replay

    @Test
    void anExactReplayAnswersDuplicateWithoutASecondEffectOrEvent() {
        watchLessonOne();
        UUID id = UUID.randomUUID();
        SyncOperation op = complete(id, s.l2Text, NOW.minusSeconds(10)); // completing publishes LessonCompleted
        long eventsBefore = s.eventsOf(LessonCompleted.class);
        assertEquals(Status.APPLIED, only(s.learner, op).status());
        assertEquals(eventsBefore + 1, s.eventsOf(LessonCompleted.class));
        SyncOperationEntity receipt = s.syncRows.get(keyOf(s.learner, id));
        clearInvocations(s.progress);

        Result replay = only(s.learner, op);

        assertDuplicateOf(Status.APPLIED, null, replay);
        verify(s.progress, never()).save(any());
        assertEquals(eventsBefore + 1, s.eventsOf(LessonCompleted.class));
        assertSame(receipt, s.syncRows.get(keyOf(s.learner, id)));
    }

    @Test
    void anExactReplayOfAnIgnoredOperationReportsIgnoredAsTheOriginalOutcome() {
        sync.sync(s.learner, List.of(position(UUID.randomUUID(), s.l1Video, 400, null, NOW.minusSeconds(60))));
        UUID id = UUID.randomUUID();
        SyncOperation behind = position(id, s.l1Video, 100, null, NOW.minusSeconds(10));
        assertEquals(Status.IGNORED, only(s.learner, behind).status());

        assertDuplicateOf(Status.IGNORED, null, only(s.learner, behind));
    }

    @Test
    void aStoredRejectionKeepsItsOriginalCodeAndIsNeverShownAsSuccess() {
        UUID id = UUID.randomUUID();
        SyncOperation locked = complete(id, s.l4Text, NOW.minusSeconds(30));
        assertEquals("LESSON_LOCKED", only(s.learner, locked).code());
        SyncOperationEntity receipt = s.syncRows.get(keyOf(s.learner, id));
        assertEquals("REJECTED", receipt.getResult());
        assertEquals(digestOf(locked), receipt.getPayloadDigest());
        clearInvocations(s.progress);

        Result replay = only(s.learner, locked);

        assertDuplicateOf(Status.REJECTED, "LESSON_LOCKED", replay);
        verify(s.progress, never()).save(any());
        assertSame(receipt, s.syncRows.get(keyOf(s.learner, id)));
    }

    @Test
    void anInvalidPayloadIsRejectedEvenWhenItsIdAlreadyHasAReceipt() {
        UUID id = UUID.randomUUID();
        sync.sync(s.learner, List.of(position(id, s.l1Video, 100, null, NOW)));
        SyncOperationEntity receipt = s.syncRows.get(keyOf(s.learner, id));

        Result invalid = only(s.learner, position(id, s.l1Video, null, null, NOW)); // no position at all

        assertEquals(Status.REJECTED, invalid.status());
        assertEquals("VALIDATION_ERROR", invalid.code());
        assertSame(receipt, s.syncRows.get(keyOf(s.learner, id)));
    }

    @Test
    void aStoredRecordedAtWithAnotherTextualPrecisionIsStillTheSamePayload() {
        UUID id = UUID.randomUUID();
        sync.sync(s.learner, List.of(position(id, s.l1Video, 100, null, Instant.parse("2026-10-18T09:00:00Z"))));

        Result replay = only(s.learner, position(id, s.l1Video, 100, null, Instant.parse("2026-10-18T09:00:00.000Z")));

        assertDuplicateOf(Status.APPLIED, null, replay);
    }

    // ------------------------------------------------------------------ AC2: the same id, a different payload

    @ParameterizedTest(name = "reusing the id with another {0} is rejected")
    @ValueSource(strings = { "type", "lesson", "course", "recordedAt", "positionSeconds", "positionPercent" })
    void reusingAnIdWithADifferentPayloadIsRejectedAndChangesNothing(String changed) {
        UUID id = UUID.randomUUID();
        SyncOperation original = position(id, s.l1Video, 100, null, NOW.minusSeconds(60));
        assertEquals(Status.APPLIED, only(s.learner, original).status());
        SyncOperationEntity receipt = s.syncRows.get(keyOf(s.learner, id));
        long eventsBefore = s.events.size();
        clearInvocations(s.progress);
        SyncOperation conflicting = switch (changed) {
            case "type" -> complete(id, s.l1Video, NOW.minusSeconds(60));
            case "lesson" -> position(id, s.l2Text, 100, null, NOW.minusSeconds(60));
            case "course" -> new SyncOperation(id, SyncOperationType.SAVE_POSITION.name(), s.draftCourse, s.l1Video, 100,
                    null, NOW.minusSeconds(60));
            case "recordedAt" -> position(id, s.l1Video, 100, null, NOW.minusSeconds(59));
            case "positionSeconds" -> position(id, s.l1Video, 500, null, NOW.minusSeconds(60));
            case "positionPercent" -> position(id, s.l1Video, 100, 10, NOW.minusSeconds(60));
            default -> throw new IllegalArgumentException(changed);
        };

        // The conflicting item is processed first (older device time); the independent item after it must still run.
        var res = sync.sync(s.learner,
                List.of(conflicting, position(UUID.randomUUID(), s.l1Video, 150, null, NOW.minusSeconds(5))));

        assertReused(res.results().get(0));
        assertEquals(Status.APPLIED, res.results().get(1).status());
        assertSame(receipt, s.syncRows.get(keyOf(s.learner, id))); // the original receipt is not overwritten
        assertEquals(digestOf(original), s.syncRows.get(keyOf(s.learner, id)).getPayloadDigest());
        verify(s.progress, times(1)).save(any()); // only the independent item wrote progress
        assertEquals(eventsBefore, s.events.size());
        assertEquals(150, study.openLesson(s.learner, s.course, s.l1Video).positionSeconds());
        assertEquals(2, s.syncRows.size());
    }

    @Test
    void aConflictingPayloadIsNeverAppliedEvenWhenItWouldHaveSucceeded() {
        watchLessonOne();
        UUID id = UUID.randomUUID();
        assertEquals(Status.APPLIED, only(s.learner, complete(id, s.l2Text, NOW.minusSeconds(10))).status());
        clearInvocations(s.progress);
        long eventsBefore = s.events.size();

        // completing lesson 3 is open now and would be accepted as a new operation
        assertReused(only(s.learner, complete(id, s.l3Document, NOW.minusSeconds(10))));

        verify(s.progress, never()).save(any());
        assertEquals(eventsBefore, s.events.size());
        assertEquals(Status.APPLIED, Status.valueOf(s.syncRows.get(keyOf(s.learner, id)).getResult()));
    }

    // ------------------------------------------------------------------ AC3: another account

    @Test
    void anotherAccountNeverSeesTheFirstAccountsReceiptAndGetsItsOwnAccessFailure() {
        UUID id = UUID.randomUUID();
        SyncOperation op = position(id, s.l1Video, 100, null, NOW);
        assertEquals(Status.APPLIED, only(s.learner, op).status());
        SyncOperationEntity learnersReceipt = s.syncRows.get(keyOf(s.learner, id));
        UUID stranger = UUID.randomUUID(); // not enrolled

        Result theirs = only(stranger, op);

        assertEquals(Status.REJECTED, theirs.status());
        assertEquals("NOT_ENROLLED", theirs.code());
        assertNull(theirs.previousStatus());
        assertSame(learnersReceipt, s.syncRows.get(keyOf(s.learner, id)));
        assertEquals("NOT_ENROLLED", s.syncRows.get(keyOf(stranger, id)).getCode()); // their own receipt
        assertEquals(2, s.syncRows.size());
    }

    @Test
    void anotherEnrolledAccountApplyingTheSameIdGetsAnIndependentOutcome() {
        UUID classmate = UUID.randomUUID();
        enrolmentService.enrol(classmate, false, s.course);
        UUID id = UUID.randomUUID();
        SyncOperation op = position(id, s.l1Video, 100, null, NOW);
        assertEquals(Status.APPLIED, only(s.learner, op).status());

        assertEquals(Status.APPLIED, only(classmate, op).status());

        assertEquals(100, study.openLesson(classmate, s.course, s.l1Video).positionSeconds());
        assertEquals(2, s.syncRows.size());
        // each account now replays against its own receipt
        assertDuplicateOf(Status.APPLIED, null, only(s.learner, op));
        assertDuplicateOf(Status.APPLIED, null, only(classmate, op));
    }

    @Test
    void aStrangersRejectionDoesNotBlockTheOwnerOfTheSameId() {
        UUID id = UUID.randomUUID();
        SyncOperation op = position(id, s.l1Video, 100, null, NOW);
        assertEquals("NOT_ENROLLED", only(UUID.randomUUID(), op).code());

        assertEquals(Status.APPLIED, only(s.learner, op).status());
    }

    // ------------------------------------------------------------------ AC4: mixed batch and repeats inside one request

    @Test
    void aMixedBatchIsAnsweredInInputOrderIncludingRepeatsOfOneId() {
        UUID a = UUID.randomUUID();
        UUID c = UUID.randomUUID();
        UUID d = UUID.randomUUID();
        SyncOperation locked = complete(c, s.l4Text, NOW.minusSeconds(30));
        SyncOperation first = position(a, s.l1Video, 100, null, NOW.minusSeconds(50));
        List<SyncOperation> batch = List.of(
                locked,                                                         // 0: rejected by a rule
                first,                                                          // 1: applied
                position(a, s.l1Video, 100, null, NOW.minusSeconds(50)),        // 2: exact repeat of 1
                position(a, s.l1Video, 300, null, NOW.minusSeconds(40)),        // 3: same id, other payload
                complete(c, s.l4Text, NOW.minusSeconds(30)),                    // 4: exact repeat of 0
                position(d, s.l1Video, null, null, NOW),                        // 5: invalid
                position(a, s.l1Video, 100, null, NOW.minusSeconds(50)));       // 6: another exact repeat of 1

        List<Result> res = sync.sync(s.learner, batch).results();

        assertEquals(7, res.size());
        assertEquals(batch.stream().map(SyncOperation::operationId).toList(),
                res.stream().map(Result::operationId).toList());
        assertEquals(Status.REJECTED, res.get(0).status());
        assertEquals("LESSON_LOCKED", res.get(0).code());
        assertEquals(Status.APPLIED, res.get(1).status());
        assertDuplicateOf(Status.APPLIED, null, res.get(2));
        assertReused(res.get(3));
        assertDuplicateOf(Status.REJECTED, "LESSON_LOCKED", res.get(4)); // the original outcome, not a rejection of its own
        assertEquals("VALIDATION_ERROR", res.get(5).code());
        assertDuplicateOf(Status.APPLIED, null, res.get(6)); // never a DUPLICATE of a DUPLICATE
        assertEquals(2, s.syncRows.size());
        assertEquals(digestOf(first), s.syncRows.get(keyOf(s.learner, a)).getPayloadDigest());
        assertEquals(100, study.openLesson(s.learner, s.course, s.l1Video).positionSeconds());
    }

    @Test
    void aRepeatAfterARetryableConcurrentUpdateInTheSameRequestIsTriedAgain() {
        StudyService racing = spy(study);
        doThrow(new OptimisticLockingFailureException("another writer won")).doCallRealMethod().when(racing)
                .savePosition(any(), any(), any(), any(), any());
        OfflineSyncService racingSync = syncServiceOver(racing);
        UUID id = UUID.randomUUID();
        SyncOperation op = position(id, s.l1Video, 100, null, NOW.minusSeconds(20));

        List<Result> res = racingSync.sync(s.learner, List.of(op, op)).results();

        assertEquals("CONCURRENT_UPDATE", res.get(0).code());
        assertEquals(Status.REJECTED, res.get(0).status());
        assertEquals(Status.APPLIED, res.get(1).status());
        assertEquals(digestOf(op), s.syncRows.get(keyOf(s.learner, id)).getPayloadDigest());
    }

    @Test
    void aConcurrentUpdateIsNotStoredSoTheNextRequestCanRetryIt() {
        StudyService racing = spy(study);
        doThrow(new OptimisticLockingFailureException("another writer won")).doCallRealMethod().when(racing)
                .savePosition(any(), any(), any(), any(), any());
        OfflineSyncService racingSync = syncServiceOver(racing);
        UUID id = UUID.randomUUID();
        SyncOperation op = position(id, s.l1Video, 100, null, NOW.minusSeconds(20));

        assertEquals("CONCURRENT_UPDATE", racingSync.sync(s.learner, List.of(op)).results().get(0).code());
        assertFalse(s.syncRows.containsKey(keyOf(s.learner, id)));

        assertEquals(Status.APPLIED, racingSync.sync(s.learner, List.of(op)).results().get(0).status());
        assertEquals(1, s.syncRows.size());
    }

    // ------------------------------------------------------------------ AC5: legacy receipts

    @Test
    void aLegacyReceiptWithoutDigestAnswersDuplicateAndIsNotAppliedAgain() {
        UUID id = UUID.randomUUID();
        SyncOperation resent = position(id, s.l1Video, 100, null, NOW.minusSeconds(60));
        SyncOperationEntity legacy = receiptWith(s.learner, resent, "APPLIED", null, null);
        s.syncRows.put(legacy.getId(), legacy);

        Result res = only(s.learner, resent);

        assertDuplicateOf(Status.APPLIED, null, res);
        verify(s.progress, never()).save(any());
        assertEquals(0, s.progressRows.size());
        assertSame(legacy, s.syncRows.get(keyOf(s.learner, id))); // no digest was invented for it
        assertNull(s.syncRows.get(keyOf(s.learner, id)).getPayloadDigest());
    }

    @Test
    void aLegacyRejectionKeepsItsStoredCodeAndAnyPayloadForThatIdIsTreatedAsAReplay() {
        UUID id = UUID.randomUUID();
        SyncOperation oldOne = complete(id, s.l4Text, NOW.minusSeconds(60));
        SyncOperationEntity legacy = receiptWith(s.learner, oldOne, "REJECTED", "LESSON_LOCKED", null);
        s.syncRows.put(legacy.getId(), legacy);

        // the old payload cannot be verified, so even a different one is answered from the stored outcome
        Result res = only(s.learner, position(id, s.l1Video, 100, null, NOW.minusSeconds(5)));

        assertDuplicateOf(Status.REJECTED, "LESSON_LOCKED", res);
        verify(s.progress, never()).save(any());
    }

    @Test
    void aLegacyReceiptOfAnotherAccountDoesNotAnswerThisAccount() {
        UUID id = UUID.randomUUID();
        SyncOperation op = position(id, s.l1Video, 100, null, NOW.minusSeconds(60));
        SyncOperationEntity legacy = receiptWith(UUID.randomUUID(), op, "APPLIED", null, null);
        s.syncRows.put(legacy.getId(), legacy);

        assertEquals(Status.APPLIED, only(s.learner, op).status());
    }

    // ------------------------------------------------------------------ AC6: losing the race to store the receipt

    /** The first save fails on the primary key because a concurrent request stored {@code winner} just before. */
    private void loseTheRaceTo(SyncOperationEntity winner) {
        doAnswer(inv -> {
            s.syncRows.put(winner.getId(), winner);
            throw new DataIntegrityViolationException("duplicate key value violates sync_operations_pkey");
        }).when(s.syncOperations).saveAndFlush(any());
    }

    @Test
    void losingTheRaceToTheSamePayloadAnswersDuplicateOfTheWinnersOutcome() {
        UUID id = UUID.randomUUID();
        SyncOperation op = position(id, s.l1Video, 100, null, NOW.minusSeconds(20));
        loseTheRaceTo(receiptWith(s.learner, op, "IGNORED", null, digestOf(op)));

        Result res = only(s.learner, op);

        assertDuplicateOf(Status.IGNORED, null, res); // the winner's stored outcome, not this request's own APPLIED
    }

    @Test
    void losingTheRaceToADifferentPayloadIsRejectedAsReusedAndTheWinnersReceiptStays() {
        UUID id = UUID.randomUUID();
        SyncOperation mine = position(id, s.l1Video, 100, null, NOW.minusSeconds(20));
        SyncOperation theirs = position(id, s.l1Video, 200, null, NOW.minusSeconds(20));
        SyncOperationEntity winner = receiptWith(s.learner, theirs, "APPLIED", null, digestOf(theirs));
        loseTheRaceTo(winner);

        Result res = only(s.learner, mine);

        assertReused(res);
        assertSame(winner, s.syncRows.get(keyOf(s.learner, id)));
    }

    @Test
    void ifTheWinnersReceiptCannotBeReadBackTheOperationIsRetryable() {
        UUID id = UUID.randomUUID();
        doThrow(new DataIntegrityViolationException("duplicate key")).when(s.syncOperations).saveAndFlush(any());

        Result res = only(s.learner, position(id, s.l1Video, 100, null, NOW.minusSeconds(20)));

        assertEquals(Status.REJECTED, res.status());
        assertEquals("CONCURRENT_UPDATE", res.code());
        assertFalse(s.syncRows.containsKey(keyOf(s.learner, id)));
    }

    // ------------------------------------------------------------------ OFF-02: apply and receipt in one transaction

    /** The service over a spied executor, to see which of its two transactional entry points each outcome uses. */
    private record Spied(OfflineSyncService service, SyncOperationExecutor executor) {
    }

    private Spied spiedExecutorOver(StudyService studyService) {
        SyncOperationExecutor executor = spy(new SyncOperationExecutor(studyService, s.syncOperations, s.clock));
        return new Spied(new OfflineSyncService(studyService, s.syncOperations, executor), executor);
    }

    @Test
    void aBusinessRuleFailureStoresItsRejectionThroughTheSeparateRejectionTransaction() {
        Spied spied = spiedExecutorOver(study);
        UUID id = UUID.randomUUID();
        SyncOperation locked = complete(id, s.l4Text, NOW.minusSeconds(30));

        Result res = spied.service().sync(s.learner, List.of(locked)).results().get(0);

        assertEquals(Status.REJECTED, res.status());
        assertEquals("LESSON_LOCKED", res.code());
        // The apply-and-record call failed as a whole, then exactly one rejection was stored by the other entry point.
        verify(spied.executor()).applyAndRecord(eq(s.learner), eq(locked), eq(SyncOperationType.COMPLETE_LESSON),
                eq(digestOf(locked)));
        verify(spied.executor()).recordRejection(s.learner, locked, SyncOperationType.COMPLETE_LESSON, digestOf(locked),
                "LESSON_LOCKED");
        verify(s.syncOperations, times(1)).saveAndFlush(any()); // the rejection receipt only
        assertEquals("REJECTED", s.syncRows.get(keyOf(s.learner, id)).getResult());
        assertEquals("LESSON_LOCKED", s.syncRows.get(keyOf(s.learner, id)).getCode());
        verify(s.progress, never()).save(any());
    }

    @Test
    void aSuccessfulOperationNeverUsesTheRejectionTransaction() {
        Spied spied = spiedExecutorOver(study);

        Result res = spied.service().sync(s.learner,
                List.of(position(UUID.randomUUID(), s.l1Video, 100, null, NOW.minusSeconds(10)))).results().get(0);

        assertEquals(Status.APPLIED, res.status());
        verify(spied.executor(), never()).recordRejection(any(), any(), any(), any(), any());
        verify(s.syncOperations, times(1)).saveAndFlush(any());
    }

    @Test
    void aConcurrentUpdateStoresNoReceiptAtAllNotEvenARejection() {
        StudyService racing = spy(study);
        doThrow(new OptimisticLockingFailureException("another writer won")).when(racing)
                .savePosition(any(), any(), any(), any(), any());
        Spied spied = spiedExecutorOver(racing);
        UUID id = UUID.randomUUID();

        Result res = spied.service().sync(s.learner,
                List.of(position(id, s.l1Video, 100, null, NOW.minusSeconds(10)))).results().get(0);

        assertEquals(Status.REJECTED, res.status());
        assertEquals("CONCURRENT_UPDATE", res.code());
        verify(spied.executor(), never()).recordRejection(any(), any(), any(), any(), any());
        verify(s.syncOperations, never()).saveAndFlush(any());
        assertFalse(s.syncRows.containsKey(keyOf(s.learner, id)));
    }

    @Test
    void aConstraintFailureWhileApplyingWithNoReceiptBehindItIsRetryableAndStoresNothing() {
        StudyService racing = spy(study);
        doThrow(new DataIntegrityViolationException("uq_lesson_progress")).when(racing)
                .savePosition(any(), any(), any(), any(), any());
        Spied spied = spiedExecutorOver(racing);
        UUID id = UUID.randomUUID();

        Result res = spied.service().sync(s.learner,
                List.of(position(id, s.l1Video, 100, null, NOW.minusSeconds(10)))).results().get(0);

        assertEquals("CONCURRENT_UPDATE", res.code());
        verify(spied.executor(), never()).recordRejection(any(), any(), any(), any(), any());
        assertFalse(s.syncRows.containsKey(keyOf(s.learner, id)));
    }

    @Test
    void losingTheRaceToStoreARejectionAnswersFromTheWinnersReceipt() {
        UUID id = UUID.randomUUID();
        SyncOperation locked = complete(id, s.l4Text, NOW.minusSeconds(30));
        SyncOperationEntity winner = receiptWith(s.learner, locked, "REJECTED", "LESSON_LOCKED", digestOf(locked));
        loseTheRaceTo(winner);

        Result res = only(s.learner, locked);

        assertDuplicateOf(Status.REJECTED, "LESSON_LOCKED", res); // the winner's receipt, not a second rejection
        assertSame(winner, s.syncRows.get(keyOf(s.learner, id)));
    }

    @Test
    void aFailureOtherThanTheKnownOnesEscapesInsteadOfBeingAnsweredAsAResult() {
        doThrow(new IllegalStateException("database went away")).when(s.syncOperations).saveAndFlush(any());
        UUID id = UUID.randomUUID();

        assertThrows(IllegalStateException.class,
                () -> sync.sync(s.learner, List.of(position(id, s.l1Video, 100, null, NOW.minusSeconds(10)))));
        assertFalse(s.syncRows.containsKey(keyOf(s.learner, id)));
    }

    @Test
    void anOperationOfAHiddenCourseIsRejectedWithoutAReceiptAndAppliedAfterTheRestore() {
        UUID id = UUID.randomUUID();
        SyncOperation op = position(id, s.l1Video, 100, null, NOW.minusSeconds(10));
        org.mockito.Mockito.doReturn(java.util.Optional.of(new com.project.online_platform.course.CourseRef(s.course,
                "Java Spring Boot", "HIDDEN", s.owner, "Owner", null))).when(s.courseApi).findCourse(any());

        Result hidden = only(s.learner, op);

        assertEquals(Status.REJECTED, hidden.status());
        assertEquals("COURSE_NOT_AVAILABLE", hidden.code());
        assertFalse(s.syncRows.containsKey(keyOf(s.learner, id))); // no receipt: the resend must not be a DUPLICATE

        org.mockito.Mockito.doReturn(java.util.Optional.of(new com.project.online_platform.course.CourseRef(s.course,
                "Java Spring Boot", "PUBLISHED", s.owner, "Owner", null))).when(s.courseApi).findCourse(any());

        assertEquals(Status.APPLIED, only(s.learner, op).status());
    }
}

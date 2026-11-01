package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.dto.request.SyncOperation;
import com.project.online_platform.learning.dto.request.SyncOperationType;
import com.project.online_platform.learning.dto.response.SyncResponse.Result;
import com.project.online_platform.learning.dto.response.SyncResponse.Status;
import com.project.online_platform.shared.error.ApiException;

/** UC-OFF-06 Synchronise offline work: FR-OFF-09, FR-OFF-12, BR-OFF-02, BR-OFF-04. */
class OfflineSyncServiceTest {

    private static final Instant NOW = LearningTestStore.NOW;
    private final LearningTestStore s = new LearningTestStore();
    private OfflineSyncService sync;
    private StudyService study;

    @BeforeEach
    void setUp() {
        LearningSettings settings = new LearningSettings(true, 90); // strict order makes the ordering visible
        LearningContextLoader loader = new LearningContextLoader(s.enrolments, s.progress, s.courseApi, settings);
        new EnrolmentService(s.enrolments, loader, s.calculator, s.courseApi, s.publisher, s.clock).enrol(s.learner, false, s.course);
        study = new StudyService(loader, s.progress, s.courseApi, settings, s.publisher, s.clock);
        sync = new OfflineSyncService(study, s.syncOperations, s.clock);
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
}

package com.project.online_platform.learning.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.learning.EnrolmentProgress;
import com.project.online_platform.learning.EnrolmentStatus;

class EnrolmentEntityTest {

    private static final Instant T0 = Instant.parse("2026-10-18T08:00:00Z");

    private static EnrolmentEntity enrol() {
        return EnrolmentEntity.enrol(UUID.randomUUID(), UUID.randomUUID(), T0);
    }

    @Test
    void completesWhenEveryLessonIsDone() {
        EnrolmentEntity e = enrol();
        assertFalse(e.completeIfFinished(3, 4, T0));
        assertEquals(75, EnrolmentProgress.of(3, 4).percent());
        assertTrue(e.completeIfFinished(4, 4, T0.plusSeconds(1)));
        assertEquals(EnrolmentStatus.COMPLETED, e.getStatus());
        assertEquals(T0.plusSeconds(1), e.getCompletedAt());
    }

    @Test
    void lessonsAddedLaterDoNotRevertCompletion() {
        EnrolmentEntity e = enrol();
        e.completeIfFinished(4, 4, T0);
        assertFalse(e.completeIfFinished(4, 5, T0));
        assertEquals(EnrolmentStatus.COMPLETED, e.getStatus());
        assertEquals(80, EnrolmentProgress.of(4, 5).percent());
    }

    @Test
    void leavingAndEnrollingAgainMakesTheEnrolmentActive() {
        EnrolmentEntity e = enrol();
        e.leave();
        assertFalse(e.grantsAccess());
        e.reEnrol(T0.plusSeconds(20));
        assertEquals(EnrolmentStatus.ACTIVE, e.getStatus());
        assertNull(e.getCompletedAt());
        assertEquals(T0.plusSeconds(20), e.getEnrolledAt());
    }

    @Test
    void olderAccessDoesNotOverwriteNewer() {
        EnrolmentEntity e = enrol();
        UUID newer = UUID.randomUUID();
        e.recordAccess(newer, T0.plusSeconds(60));
        e.recordAccess(UUID.randomUUID(), T0.plusSeconds(30));
        assertEquals(newer, e.getLastLessonId());
    }
}

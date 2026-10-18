package com.project.online_platform.learning.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.project.online_platform.learning.EnrolmentStatus;

class EnrolmentEntityTest {

    private static final Instant T0 = Instant.parse("2026-10-18T08:00:00Z");

    private static EnrolmentEntity enrol(int lessons) {
        return EnrolmentEntity.enrol(UUID.randomUUID(), UUID.randomUUID(), lessons, T0);
    }

    @Test
    void completesWhenEveryLessonIsDone() {
        EnrolmentEntity e = enrol(4);
        assertFalse(e.applyProgress(3, 4, T0));
        assertEquals(75, e.getProgressPercent());
        assertTrue(e.applyProgress(4, 4, T0.plusSeconds(1)));
        assertEquals(EnrolmentStatus.COMPLETED, e.getStatus());
    }

    @Test
    void lessonsAddedLaterDoNotRevertCompletion() {
        EnrolmentEntity e = enrol(4);
        e.applyProgress(4, 4, T0);
        assertFalse(e.applyProgress(4, 5, T0));
        assertEquals(EnrolmentStatus.COMPLETED, e.getStatus());
        assertEquals(80, e.getProgressPercent());
    }

    @Test
    void leavingKeepsProgress() {
        EnrolmentEntity e = enrol(4);
        e.applyProgress(2, 4, T0);
        e.leave(T0.plusSeconds(10));
        assertFalse(e.grantsAccess());
        e.reEnrol(T0.plusSeconds(20));
        assertEquals(EnrolmentStatus.ACTIVE, e.getStatus());
        assertNull(e.getLeftAt());
        assertEquals(2, e.getCompletedLessons());
    }

    @Test
    void olderAccessDoesNotOverwriteNewer() {
        EnrolmentEntity e = enrol(4);
        UUID newer = UUID.randomUUID();
        e.recordAccess(newer, T0.plusSeconds(60));
        e.recordAccess(UUID.randomUUID(), T0.plusSeconds(30));
        assertEquals(newer, e.getLastLessonId());
    }
}

package com.project.online_platform.learning.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** Position rules: newest wins online, furthest wins offline (BR-OFF-02), completion never reverted. */
class LessonProgressEntityTest {

    private static final Instant T0 = Instant.parse("2026-10-18T08:00:00Z");

    private static LessonProgressEntity fresh() {
        return LessonProgressEntity.start(UUID.randomUUID(), UUID.randomUUID(), T0);
    }

    @Test
    void onlineNewestWinsSoRewindIsKept() {
        LessonProgressEntity p = fresh();
        assertTrue(p.applyLatest(300, null, T0.plusSeconds(10), T0));
        assertTrue(p.applyLatest(120, null, T0.plusSeconds(20), T0));
        assertEquals(120, p.getPositionSeconds());
        assertEquals(300, p.getFurthestSeconds());
    }

    @Test
    void onlineOlderUpdateIsIgnored() {
        LessonProgressEntity p = fresh();
        p.applyLatest(200, null, T0.plusSeconds(60), T0);
        assertFalse(p.applyLatest(500, null, T0.plusSeconds(30), T0));
        assertEquals(200, p.getPositionSeconds());
        assertEquals(500, p.getFurthestSeconds(), "the learner did reach 500 s");
    }

    @Test
    void offlineFurthestPositionWins() {
        LessonProgressEntity p = fresh();
        p.applyLatest(400, null, T0.plusSeconds(60), T0);
        assertFalse(p.applyFurthest(100, null, T0.plusSeconds(90), T0));
        assertEquals(400, p.getPositionSeconds());
        assertTrue(p.applyFurthest(450, null, T0.plusSeconds(10), T0));
        assertEquals(450, p.getPositionSeconds());
    }

    @Test
    void completionIsNeverReverted() {
        LessonProgressEntity p = fresh();
        assertTrue(p.markCompleted(T0.plusSeconds(5)));
        assertFalse(p.markCompleted(T0.plusSeconds(9)));
        assertEquals(T0.plusSeconds(5), p.getCompletedAt());
        p.applyLatest(null, 10, T0.plusSeconds(20), T0);
        assertTrue(p.isCompleted());
    }
}

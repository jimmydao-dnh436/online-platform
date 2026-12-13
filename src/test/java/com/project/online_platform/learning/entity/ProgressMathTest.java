package com.project.online_platform.learning.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** BR-LRN-01 and BR-LRN-02. */
class ProgressMathTest {

    @Test
    void percentIsRoundedDown() {
        assertEquals(0, ProgressMath.percent(0, 18));
        assertEquals(33, ProgressMath.percent(6, 18));
        assertEquals(94, ProgressMath.percent(17, 18));
        assertEquals(100, ProgressMath.percent(18, 18));
        assertEquals(0, ProgressMath.percent(3, 0), "a course with no lesson has 0%");
    }

    @Test
    void ninetyPercentThreshold() {
        assertEquals(540, ProgressMath.requiredSeconds(600, 90));
        assertEquals(91, ProgressMath.requiredSeconds(101, 90));
        assertFalse(ProgressMath.videoWatched(539, 600, 90));
        assertTrue(ProgressMath.videoWatched(540, 600, 90));
        assertTrue(ProgressMath.videoWatched(null, null, 90), "unknown duration: no threshold");
        assertTrue(ProgressMath.documentRead(90, 90));
        assertFalse(ProgressMath.documentRead(null, 90));
    }
}

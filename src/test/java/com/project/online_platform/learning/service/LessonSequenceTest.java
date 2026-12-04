package com.project.online_platform.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.project.online_platform.learning.LearningTestStore;
import com.project.online_platform.learning.entity.LessonProgressStatus;

/** FR-LRN-04, OQ-02, FR-LRN-13. */
class LessonSequenceTest {

    private final LearningTestStore s = new LearningTestStore();

    @Test
    void withoutLockingEveryLessonIsOpen() {
        LessonSequence seq = LessonSequence.of(s.lessons, Map.of(), false);
        assertEquals(LessonState.NOT_STARTED, seq.stateOf(s.l4Text));
        assertEquals(LessonSequence.Access.OPEN, seq.access(s.l4Text));
    }

    @Test
    void withLockingOnlyTheNextLessonIsOpen() {
        LessonSequence seq = LessonSequence.of(s.lessons, Map.of(s.l1Video, LessonProgressStatus.COMPLETED), true);
        assertEquals(LessonState.NOT_STARTED, seq.stateOf(s.l2Text));
        assertEquals(LessonState.LOCKED, seq.stateOf(s.l3Document));
        assertEquals(LessonState.NOT_STARTED, seq.withCompleted(s.l2Text).stateOf(s.l3Document));
    }

    @Test
    void progressOfRemovedLessonsIsIgnored() {
        LessonSequence seq = LessonSequence.of(s.lessons,
                Map.of(s.l1Video, LessonProgressStatus.COMPLETED, java.util.UUID.randomUUID(), LessonProgressStatus.COMPLETED),
                false);
        assertEquals(1, seq.completedCount());
        assertEquals(4, seq.totalCount());
    }

    @Test
    void navigation() {
        LessonSequence seq = LessonSequence.of(s.lessons, Map.of(), false);
        assertEquals(s.l3Document, seq.next(s.l2Text).orElseThrow().lessonId());
        assertTrue(seq.previous(s.l1Video).isEmpty());
        assertTrue(seq.next(s.l4Text).isEmpty());
    }
}

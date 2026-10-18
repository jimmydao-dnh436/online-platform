package com.project.online_platform.learning.service;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.project.online_platform.course.LessonRef;
import com.project.online_platform.learning.entity.LessonProgressStatus;

/**
 * The lessons of one course in the instructor's order combined with one learner's progress. Pure logic.
 * <ul>
 * <li>FR-LRN-04: order and previous / next navigation;</li>
 * <li>BR-LRN-01: only lessons currently in the course count (FR-LRN-13: progress of a removed lesson is ignored);</li>
 * <li>OQ-02: when {@code sequentialUnlock} is on, a lesson opens only after every earlier lesson is completed.</li>
 * </ul>
 */
public final class LessonSequence {

    public enum Access {
        OPEN,
        LOCKED,
        NOT_IN_COURSE
    }

    private final List<LessonRef> lessons;
    private final Map<UUID, Integer> indexById = new HashMap<>();
    private final Map<UUID, LessonProgressStatus> statusByLesson;
    private final boolean sequentialUnlock;
    private final int firstIncompleteIndex;
    private final int completedCount;

    private LessonSequence(List<LessonRef> orderedLessons, Map<UUID, LessonProgressStatus> statusByLesson,
            boolean sequentialUnlock) {
        this.lessons = List.copyOf(orderedLessons);
        this.statusByLesson = Collections.unmodifiableMap(new HashMap<>(statusByLesson));
        this.sequentialUnlock = sequentialUnlock;
        int firstIncomplete = lessons.size();
        int completed = 0;
        for (int i = 0; i < lessons.size(); i++) {
            UUID id = lessons.get(i).lessonId();
            indexById.put(id, i);
            if (statusByLesson.get(id) == LessonProgressStatus.COMPLETED) {
                completed++;
            } else if (firstIncomplete == lessons.size()) {
                firstIncomplete = i;
            }
        }
        this.firstIncompleteIndex = firstIncomplete;
        this.completedCount = completed;
    }

    public static LessonSequence of(List<LessonRef> orderedLessons, Map<UUID, LessonProgressStatus> statusByLesson,
            boolean sequentialUnlock) {
        return new LessonSequence(orderedLessons, statusByLesson, sequentialUnlock);
    }

    public List<LessonRef> lessons() {
        return lessons;
    }

    public int totalCount() {
        return lessons.size();
    }

    public int completedCount() {
        return completedCount;
    }

    public boolean allCompleted() {
        return !lessons.isEmpty() && completedCount == lessons.size();
    }

    public Optional<LessonRef> find(UUID lessonId) {
        Integer i = indexById.get(lessonId);
        return i == null ? Optional.empty() : Optional.of(lessons.get(i));
    }

    public LessonState stateOf(UUID lessonId) {
        Integer i = indexById.get(lessonId);
        if (i == null) {
            throw new IllegalArgumentException("lesson " + lessonId + " is not in this course");
        }
        LessonProgressStatus s = statusByLesson.get(lessonId);
        if (s == LessonProgressStatus.COMPLETED) {
            return LessonState.COMPLETED;
        }
        if (sequentialUnlock && i > firstIncompleteIndex) {
            return LessonState.LOCKED;
        }
        return s == LessonProgressStatus.IN_PROGRESS ? LessonState.IN_PROGRESS : LessonState.NOT_STARTED;
    }

    public Access access(UUID lessonId) {
        if (!indexById.containsKey(lessonId)) {
            return Access.NOT_IN_COURSE;
        }
        return stateOf(lessonId) == LessonState.LOCKED ? Access.LOCKED : Access.OPEN;
    }

    /** First lesson in order that is not completed; empty when all are. */
    public Optional<LessonRef> firstIncomplete() {
        return firstIncompleteIndex < lessons.size() ? Optional.of(lessons.get(firstIncompleteIndex)) : Optional.empty();
    }

    public Optional<LessonRef> next(UUID lessonId) {
        Integer i = indexById.get(lessonId);
        return i == null || i + 1 >= lessons.size() ? Optional.empty() : Optional.of(lessons.get(i + 1));
    }

    public Optional<LessonRef> previous(UUID lessonId) {
        Integer i = indexById.get(lessonId);
        return i == null || i == 0 ? Optional.empty() : Optional.of(lessons.get(i - 1));
    }

    public Optional<LessonRef> first() {
        return lessons.isEmpty() ? Optional.empty() : Optional.of(lessons.get(0));
    }

    public Optional<LessonRef> last() {
        return lessons.isEmpty() ? Optional.empty() : Optional.of(lessons.get(lessons.size() - 1));
    }

    /** The same sequence with one more lesson completed. */
    public LessonSequence withCompleted(UUID lessonId) {
        Map<UUID, LessonProgressStatus> copy = new HashMap<>(statusByLesson);
        copy.put(lessonId, LessonProgressStatus.COMPLETED);
        return new LessonSequence(lessons, copy, sequentialUnlock);
    }
}

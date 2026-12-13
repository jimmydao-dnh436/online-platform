package com.project.online_platform.learning.service;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.LessonMaterial;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.LearningEvents;
import com.project.online_platform.learning.dto.request.SavePositionRequest;
import com.project.online_platform.learning.dto.response.CompleteLessonResponse;
import com.project.online_platform.learning.dto.response.CourseOutlineResponse;
import com.project.online_platform.learning.dto.response.CourseOutlineResponse.ChapterOutline;
import com.project.online_platform.learning.dto.response.CourseOutlineResponse.LessonOutline;
import com.project.online_platform.learning.dto.response.LessonProgressResponse;
import com.project.online_platform.learning.dto.response.LessonViewResponse;
import com.project.online_platform.learning.dto.response.ProgressResponse;
import com.project.online_platform.learning.dto.response.ResumeResponse;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.entity.LessonProgressEntity;
import com.project.online_platform.learning.entity.ProgressMath;
import com.project.online_platform.learning.exception.LearningErrors;
import com.project.online_platform.learning.repository.LessonProgressRepository;

/**
 * UC-LRN-03 Study a lesson, UC-LRN-04 Save and resume position, UC-LRN-05 Complete lessons and track progress.
 * Also used by {@link OfflineSyncService} to apply offline operations (UC-OFF-06).
 */
@Service
@Transactional
public class StudyService {

    /** How a position update is merged with the stored one (see {@link LessonProgressEntity}). */
    public enum PositionMode {
        /** Online: the newest position wins. */
        LATEST,
        /** Offline synchronisation, BR-OFF-02: the furthest position wins. */
        FURTHEST
    }

    private final LearningContextLoader contextLoader;
    private final LessonProgressRepository progressRepository;
    private final CourseApi courseApi;
    private final LearningSettings settings;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public StudyService(LearningContextLoader contextLoader, LessonProgressRepository progressRepository,
            CourseApi courseApi, LearningSettings settings, ApplicationEventPublisher events, Clock clock) {
        this.contextLoader = contextLoader;
        this.progressRepository = progressRepository;
        this.courseApi = courseApi;
        this.settings = settings;
        this.events = events;
        this.clock = clock;
    }

    /** FR-LRN-04 / FR-LRN-09: chapters and lessons in order, each with the learner's state. */
    // Read-write on purpose: opening the outline repairs an enrolment left ACTIVE at full progress (see
    // completeInternal), which is the only write this method can make.
    @Transactional
    public CourseOutlineResponse outline(UUID userId, UUID courseId) {
        LearningContext ctx = contextLoader.loadForLearner(userId, courseId);
        LessonSequence seq = ctx.sequence();
        completeCourseIfFinished(ctx.enrolment(), seq, clock.instant());
        Map<UUID, List<LessonRef>> byChapter = new LinkedHashMap<>();
        for (LessonRef l : seq.lessons()) {
            byChapter.computeIfAbsent(l.chapterId(), k -> new ArrayList<>()).add(l);
        }
        List<ChapterOutline> chapters = new ArrayList<>();
        for (List<LessonRef> chapterLessons : byChapter.values()) {
            LessonRef first = chapterLessons.get(0);
            List<LessonOutline> items = chapterLessons.stream()
                    .map(l -> new LessonOutline(l.lessonId(), l.title(), l.type(), l.lessonPosition(),
                            l.durationSeconds(), seq.stateOf(l.lessonId())))
                    .toList();
            int done = (int) items.stream().filter(i -> i.state() == LessonState.COMPLETED).count();
            chapters.add(new ChapterOutline(first.chapterId(), first.chapterTitle(), first.chapterPosition(), done,
                    items.size(), items));
        }
        String title = courseApi.findCourse(courseId).map(CourseRef::title).orElse(null);
        return new CourseOutlineResponse(courseId, title, progress(ctx.enrolment(), seq), chapters);
    }

    /** FR-LRN-05 / FR-LRN-07 / FR-LRN-11: open a lesson with its saved position. Read-only. */
    @Transactional(readOnly = true)
    public LessonViewResponse openLesson(UUID userId, UUID courseId, UUID lessonId) {
        LearningContext ctx = contextLoader.loadForStudy(userId, courseId);
        LessonRef lesson = requireOpen(ctx, lessonId);
        LessonSequence seq = ctx.sequence();
        LessonProgressEntity p = ctx.progressOf(lessonId).orElse(null);
        // Read only now: the enrolment, the study permission and the lesson's access were all decided above, so the
        // material of a lesson that is locked, missing or not in this course is never loaded. A lesson that vanished
        // between the two reads is reported as missing instead of being shown without its material.
        LessonMaterial material = courseApi.findLessonMaterial(courseId, lessonId)
                .orElseThrow(() -> LearningErrors.lessonNotFound(lessonId));
        return new LessonViewResponse(courseId, lessonId, lesson.title(), lesson.type(), lesson.durationSeconds(),
                seq.stateOf(lessonId),
                p == null ? null : p.getPositionSeconds(),
                p == null ? null : p.getPositionPercent(),
                seq.previous(lessonId).map(LessonRef::lessonId).orElse(null),
                seq.next(lessonId).map(LessonRef::lessonId).orElse(null),
                material.contentUrl(), material.content());
    }

    /** FR-LRN-06 (online) or FR-OFF-07 (replayed by sync). A lesson reaching the threshold is completed (BR-LRN-02). */
    public LessonProgressResponse savePosition(UUID userId, UUID courseId, UUID lessonId, SavePositionRequest req,
            PositionMode mode) {
        if (req.positionSeconds() == null && req.positionPercent() == null) {
            throw LearningErrors.invalidPosition();
        }
        LearningContext ctx = contextLoader.loadForStudy(userId, courseId);
        LessonRef lesson = requireOpen(ctx, lessonId);
        Instant now = clock.instant();
        Instant at = clampToNow(req.recordedAt(), now);

        Integer seconds = req.positionSeconds();
        if (seconds != null && lesson.durationSeconds() != null && seconds > lesson.durationSeconds()) {
            seconds = lesson.durationSeconds();
        }
        LessonProgressEntity p = ctx.progressOf(lessonId)
                .orElseGet(() -> LessonProgressEntity.start(ctx.enrolment().getId(), lessonId));
        boolean applied = mode == PositionMode.FURTHEST
                ? p.applyFurthest(seconds, req.positionPercent(), at)
                : p.applyLatest(seconds, req.positionPercent(), at);
        progressRepository.save(p);
        ctx.enrolment().recordAccess(lessonId, at);

        LessonSequence seq = ctx.sequence();
        if (!p.isCompleted() && reachedThreshold(lesson, p)) {
            seq = completeInternal(ctx, lesson, p, at, now);
        }
        LessonState state = p.isCompleted() ? LessonState.COMPLETED : LessonState.IN_PROGRESS;
        return new LessonProgressResponse(lessonId, state, p.getPositionSeconds(), p.getPositionPercent(),
                p.getCompletedAt(), applied, progress(ctx.enrolment(), seq));
    }

    /** FR-LRN-08: idempotent. A video needs the threshold first (BR-LRN-02); documents, slides and text can be marked. */
    public CompleteLessonResponse complete(UUID userId, UUID courseId, UUID lessonId, Instant recordedAt) {
        LearningContext ctx = contextLoader.loadForStudy(userId, courseId);
        LessonRef lesson = requireOpen(ctx, lessonId);
        Instant now = clock.instant();
        Instant at = clampToNow(recordedAt, now);
        LessonProgressEntity p = ctx.progressOf(lessonId)
                .orElseGet(() -> LessonProgressEntity.start(ctx.enrolment().getId(), lessonId));
        if (lesson.isVideo() && !p.isCompleted() && !reachedThreshold(lesson, p)) {
            throw LearningErrors.thresholdNotMet(settings.completionThresholdPercent());
        }
        ctx.enrolment().recordAccess(lessonId, at);
        LessonSequence after = completeInternal(ctx, lesson, p, at, now);
        return new CompleteLessonResponse(lessonId, p.getCompletedAt(), progress(ctx.enrolment(), after),
                after.next(lessonId).map(LessonRef::lessonId).orElse(null));
    }

    /** FR-LRN-07: where "Continue" goes. */
    @Transactional(readOnly = true)
    public ResumeResponse resume(UUID userId, UUID courseId) {
        LearningContext ctx = contextLoader.loadForLearner(userId, courseId);
        EnrolmentEntity e = ctx.enrolment();
        LessonSequence seq = ctx.sequence();
        if (e.getStatus() == EnrolmentStatus.COMPLETED || seq.allCompleted()) {
            return resumeAt(ctx, courseId, seq.first().orElse(null), ResumeResponse.Reason.COURSE_COMPLETED);
        }
        UUID last = e.getLastLessonId();
        if (last != null && seq.find(last).isPresent()) {
            return resumeAt(ctx, courseId, seq.find(last).get(), ResumeResponse.Reason.LAST_LESSON);
        }
        LessonRef target = seq.firstIncomplete().or(seq::first).orElse(null);
        return resumeAt(ctx, courseId, target,
                last == null ? ResumeResponse.Reason.NOT_STARTED : ResumeResponse.Reason.LAST_LESSON_REMOVED);
    }

    /** FR-LRN-09: progress calculated from the course's current lessons. */
    @Transactional(readOnly = true)
    public ProgressResponse progress(UUID userId, UUID courseId) {
        LearningContext ctx = contextLoader.loadForLearner(userId, courseId);
        return progress(ctx.enrolment(), ctx.sequence());
    }

    // ------------------------------------------------------------------ helpers

    private boolean reachedThreshold(LessonRef lesson, LessonProgressEntity p) {
        int threshold = settings.completionThresholdPercent();
        if (lesson.isVideo()) {
            return ProgressMath.videoWatched(p.getFurthestSeconds(), lesson.durationSeconds(), threshold);
        }
        if (lesson.isDocument() || lesson.isSlides()) { // BR-LRN-02: slides count like a document
            return ProgressMath.documentRead(p.getFurthestPercent(), threshold);
        }
        return false; // TEXT lessons are completed by the learner
    }

    private LessonSequence completeInternal(LearningContext ctx, LessonRef lesson, LessonProgressEntity p, Instant at,
            Instant now) {
        if (!p.markCompleted(at)) {
            // Already completed, so this is a repeat or a replay. It must still check the course: two concurrent
            // completions of the last two lessons each see "one lesson left" and neither finishes the course, and the
            // enrolment row may not even change (an old recordedAt does not move the access time), so no version
            // conflict makes either of them retry. Completing the same lesson again is the natural retry.
            completeCourseIfFinished(ctx.enrolment(), ctx.sequence(), now);
            return ctx.sequence();
        }
        progressRepository.save(p);
        LessonSequence after = ctx.sequence().withCompleted(lesson.lessonId());
        EnrolmentEntity e = ctx.enrolment();
        boolean courseCompleted = e.completeIfFinished(after.completedCount(), after.totalCount(), now);
        events.publishEvent(new LearningEvents.LessonCompleted(e.getId(), e.getUserId(), e.getCourseId(),
                lesson.lessonId(), ProgressMath.percent(after.completedCount(), after.totalCount()), at));
        if (courseCompleted) {
            events.publishEvent(new LearningEvents.CourseCompleted(e.getId(), e.getUserId(), e.getCourseId(), now));
        }
        return after;
    }

    /** Idempotent: {@code completeIfFinished} only acts on an ACTIVE enrolment, so the event is published once. */
    private void completeCourseIfFinished(EnrolmentEntity e, LessonSequence seq, Instant now) {
        if (e.completeIfFinished(seq.completedCount(), seq.totalCount(), now)) {
            events.publishEvent(new LearningEvents.CourseCompleted(e.getId(), e.getUserId(), e.getCourseId(), now));
        }
    }

    private static LessonRef requireOpen(LearningContext ctx, UUID lessonId) {
        LessonSequence seq = ctx.sequence();
        return switch (seq.access(lessonId)) {
            case NOT_IN_COURSE -> throw LearningErrors.lessonNotFound(lessonId);
            case LOCKED -> throw LearningErrors.lessonLocked(seq.firstIncomplete().map(LessonRef::lessonId).orElse(null));
            case OPEN -> seq.find(lessonId).orElseThrow();
        };
    }

    /** BR-OFF-04: device time only orders operations; a device clock ahead of the server is cut to now. */
    private static Instant clampToNow(Instant recordedAt, Instant now) {
        return recordedAt == null || recordedAt.isAfter(now) ? now : recordedAt;
    }

    private static ProgressResponse progress(EnrolmentEntity e, LessonSequence seq) {
        return new ProgressResponse(e.getCourseId(), ProgressMath.percent(seq.completedCount(), seq.totalCount()),
                seq.completedCount(), seq.totalCount(), e.getStatus());
    }

    private static ResumeResponse resumeAt(LearningContext ctx, UUID courseId, LessonRef lesson,
            ResumeResponse.Reason reason) {
        if (lesson == null) {
            return new ResumeResponse(courseId, null, null, null, reason);
        }
        LessonProgressEntity p = ctx.progressOf(lesson.lessonId()).orElse(null);
        return new ResumeResponse(courseId, lesson.lessonId(), p == null ? null : p.getPositionSeconds(),
                p == null ? null : p.getPositionPercent(), reason);
    }
}

package com.project.online_platform.learning.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.learning.EnrolmentProgress;
import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.LearningEvents;
import com.project.online_platform.learning.dto.response.EnrolmentResponse;
import com.project.online_platform.learning.dto.response.MyCourseItem;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.exception.LearningErrors;
import com.project.online_platform.learning.repository.EnrolmentRepository;

/** UC-LRN-01 Enrol in or leave a course, UC-LRN-02 View My Courses. */
@Service
@Transactional
public class EnrolmentService {

    /** {@code created=false}: a learner who had left was enrolled again and kept the progress (OQ-05). */
    public record EnrolResult(EnrolmentResponse enrolment, boolean created) {
    }

    private final EnrolmentRepository enrolments;
    private final LearningContextLoader contextLoader;
    private final EnrolmentProgressCalculator progressCalculator;
    private final CourseApi courseApi;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public EnrolmentService(EnrolmentRepository enrolments, LearningContextLoader contextLoader,
            EnrolmentProgressCalculator progressCalculator, CourseApi courseApi, ApplicationEventPublisher events,
            Clock clock) {
        this.enrolments = enrolments;
        this.contextLoader = contextLoader;
        this.progressCalculator = progressCalculator;
        this.courseApi = courseApi;
        this.events = events;
        this.clock = clock;
    }

    /** FR-LRN-01. */
    public EnrolResult enrol(UUID userId, boolean isAdmin, UUID courseId) {
        if (isAdmin) {
            throw LearningErrors.enrolmentForbidden("Administrator accounts do not study courses");
        }
        // Before every check: a team change or a hide of this course now waits for this enrolment, or is seen by it.
        courseApi.lockForEnrolment(courseId);
        CourseRef course = courseApi.findCourse(courseId).orElseThrow(() -> LearningErrors.courseNotFound(courseId));
        if (!course.isPublished()) {
            throw LearningErrors.courseNotPublished();
        }
        if (courseApi.isCourseTeamMember(courseId, userId)) {
            throw LearningErrors.courseTeamCannotEnrol();
        }
        Instant now = clock.instant();

        Optional<EnrolmentEntity> existing = enrolments.findByUserIdAndCourseId(userId, courseId);
        if (existing.isPresent()) {
            EnrolmentEntity e = existing.get();
            if (e.getStatus() != EnrolmentStatus.DROPPED) {
                throw LearningErrors.alreadyEnrolled();
            }
            requireOpenForEnrolment(courseId);
            e.reEnrol(now);
            LessonSequence seq = contextLoader.load(e).sequence();
            boolean completedNow = e.completeIfFinished(seq.completedCount(), seq.totalCount(), now);
            events.publishEvent(new LearningEvents.Enrolled(e.getId(), userId, courseId, true, now));
            if (completedNow) {
                events.publishEvent(new LearningEvents.CourseCompleted(e.getId(), userId, courseId, now));
            }
            return new EnrolResult(EnrolmentResponse.from(e, EnrolmentProgress.of(seq.completedCount(), seq.totalCount())), false);
        }

        requireOpenForEnrolment(courseId);
        int totalLessons = courseApi.findOrderedLessons(courseId).size();
        EnrolmentEntity created;
        try {
            created = enrolments.saveAndFlush(EnrolmentEntity.enrol(userId, courseId, now));
        } catch (DataIntegrityViolationException raceWithAnotherRequest) {
            throw LearningErrors.alreadyEnrolled();
        }
        events.publishEvent(new LearningEvents.Enrolled(created.getId(), userId, courseId, false, now));
        return new EnrolResult(EnrolmentResponse.from(created, EnrolmentProgress.of(0, totalLessons)), true);
    }

    /** A course of a PRIVATE category takes nobody new; learners who are already enrolled keep their access. */
    private void requireOpenForEnrolment(UUID courseId) {
        if (courseApi.isInPrivateCategory(courseId)) {
            throw LearningErrors.courseNotOpenForEnrolment();
        }
    }

    /** FR-LRN-02: progress is kept (OQ-05). */
    public void leave(UUID userId, UUID courseId) {
        EnrolmentEntity e = enrolments.findByUserIdAndCourseId(userId, courseId)
                .filter(EnrolmentEntity::grantsAccess)
                .orElseThrow(LearningErrors::enrolmentNotFound);
        if (e.getStatus() == EnrolmentStatus.COMPLETED) {
            throw LearningErrors.enrolmentCompleted();
        }
        Instant now = clock.instant();
        e.leave();
        events.publishEvent(new LearningEvents.LeftCourse(e.getId(), userId, courseId, now));
    }

    /** The caller's enrolment in a course (course page button). Not enrolled or left: 404. */
    @Transactional(readOnly = true)
    public EnrolmentResponse get(UUID userId, UUID courseId) {
        return enrolments.findByUserIdAndCourseId(userId, courseId)
                .filter(EnrolmentEntity::grantsAccess)
                .map(e -> EnrolmentResponse.from(e, progressCalculator.of(e)))
                .orElseThrow(LearningErrors::enrolmentNotFound);
    }

    /** FR-LRN-03: "In progress" (ACTIVE, default) or "Completed" tab. */
    @Transactional(readOnly = true)
    public Page<MyCourseItem> myCourses(UUID userId, EnrolmentStatus status, Pageable pageable) {
        EnrolmentStatus tab = status == null ? EnrolmentStatus.ACTIVE : status;
        if (tab == EnrolmentStatus.DROPPED) {
            throw LearningErrors.invalidStatusFilter();
        }
        Page<EnrolmentEntity> page = enrolments.findMyCourses(userId, tab, pageable);
        List<UUID> courseIds = page.getContent().stream().map(EnrolmentEntity::getCourseId).distinct().toList();
        List<UUID> lessonIds = page.getContent().stream().map(EnrolmentEntity::getLastLessonId)
                .filter(Objects::nonNull).distinct().toList();
        Map<UUID, CourseRef> courses = courseIds.isEmpty() ? Map.of() : courseApi.findCourses(courseIds);
        Map<UUID, LessonRef> lessons = lessonIds.isEmpty() ? Map.of() : courseApi.findLessons(lessonIds);
        Map<UUID, EnrolmentProgress> progress = progressCalculator.of(page.getContent());
        return page.map(e -> {
            CourseRef c = courses.get(e.getCourseId());
            LessonRef last = e.getLastLessonId() == null ? null : lessons.get(e.getLastLessonId());
            return new MyCourseItem(e.getId(), e.getCourseId(),
                    c == null ? null : c.title(), c == null ? null : c.thumbnailUrl(), c == null ? null : c.ownerName(),
                    e.getStatus(), progress.get(e.getId()).percent(), e.getLastLessonId(), last == null ? null : last.title(),
                    e.getLastAccessedAt());
        });
    }
}

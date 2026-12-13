package com.project.online_platform.learning;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.CourseRef;
import com.project.online_platform.course.LessonMaterial;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.entity.LessonProgressEntity;
import com.project.online_platform.learning.entity.SyncOperationEntity;
import com.project.online_platform.learning.entity.SyncOperationKey;
import com.project.online_platform.learning.repository.EnrolmentRepository;
import com.project.online_platform.learning.repository.LessonProgressRepository;
import com.project.online_platform.learning.repository.SyncOperationRepository;
import com.project.online_platform.learning.service.EnrolmentProgressCalculator;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.CourseRoles;
import com.project.online_platform.shared.security.rbac.RbacTestPolicies;

/**
 * Test data and in-memory repositories (Mockito mocks backed by lists).
 * Course: published, owned by OWNER with ASSISTANT as its teaching assistant, chapter 1 = video L1 (600 s) + text L2, chapter 2 = document L3 + text L4.
 */
public final class LearningTestStore {

    public static final Instant NOW = Instant.parse("2026-10-18T10:00:00Z");
    public final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    public final UUID course = UUID.randomUUID();
    public final UUID draftCourse = UUID.randomUUID();
    public final UUID owner = UUID.randomUUID();
    public final UUID assistant = UUID.randomUUID();
    public final UUID learner = UUID.randomUUID();
    public final UUID chapter1 = UUID.randomUUID();
    public final UUID chapter2 = UUID.randomUUID();
    public final UUID l1Video = UUID.randomUUID();
    public final UUID l2Text = UUID.randomUUID();
    public final UUID l3Document = UUID.randomUUID();
    public final UUID l4Text = UUID.randomUUID();
    public final List<LessonRef> lessons = List.of(
            new LessonRef(l1Video, course, chapter1, "Getting started", 1, 1, "Setup", "VIDEO", 600),
            new LessonRef(l2Text, course, chapter1, "Getting started", 1, 2, "REST", "TEXT", null),
            new LessonRef(l3Document, course, chapter2, "Going further", 2, 1, "Validation", "DOCUMENT", null),
            new LessonRef(l4Text, course, chapter2, "Going further", 2, 2, "Testing", "TEXT", null));

    /** Material the instructor added, by lesson id; a lesson of the course with no entry has none. */
    public final Map<UUID, LessonMaterial> materials = new HashMap<>();

    public final List<EnrolmentEntity> enrolmentRows = new ArrayList<>();
    public final List<LessonProgressEntity> progressRows = new ArrayList<>();
    public final Map<SyncOperationKey, SyncOperationEntity> syncRows = new HashMap<>();
    public final List<Object> events = new ArrayList<>();

    public final EnrolmentRepository enrolments = mock(EnrolmentRepository.class);
    public final LessonProgressRepository progress = mock(LessonProgressRepository.class);
    public final SyncOperationRepository syncOperations = mock(SyncOperationRepository.class);
    public final CourseApi courseApi = mock(CourseApi.class);
    public final EnrolmentProgressCalculator calculator = new EnrolmentProgressCalculator(progress, courseApi);
    public final ApplicationEventPublisher publisher = events::add;
    /** The default permission matrix (V8 plus V16), so services under test decide exactly as in production. */
    public final AccessPolicy policy = RbacTestPolicies.seededPolicy();

    public LearningTestStore() {
        when(enrolments.findByUserIdAndCourseId(any(), any())).thenAnswer(inv -> enrolmentRows.stream()
                .filter(e -> e.getUserId().equals(inv.getArgument(0)) && e.getCourseId().equals(inv.getArgument(1)))
                .findFirst());
        when(enrolments.saveAndFlush(any())).thenAnswer(inv -> addEnrolment(inv.getArgument(0)));
        when(enrolments.save(any())).thenAnswer(inv -> addEnrolment(inv.getArgument(0)));
        when(progress.findByEnrolmentId(any())).thenAnswer(inv -> progressRows.stream()
                .filter(p -> p.getEnrolmentId().equals(inv.getArgument(0))).toList());
        when(progress.save(any())).thenAnswer(inv -> {
            LessonProgressEntity p = inv.getArgument(0);
            if (!progressRows.contains(p)) {
                progressRows.add(p);
            }
            return p;
        });
        when(progress.findCompletedLessons(any())).thenAnswer(inv -> {
            Collection<?> ids = inv.getArgument(0);
            List<Object[]> rows = new ArrayList<>();
            progressRows.stream().filter(p -> ids.contains(p.getEnrolmentId()) && p.isCompleted())
                    .forEach(p -> rows.add(new Object[] { p.getEnrolmentId(), p.getLessonId() }));
            return rows;
        });
        when(syncOperations.findById(any()))
                .thenAnswer(inv -> Optional.ofNullable(syncRows.get(inv.<SyncOperationKey>getArgument(0))));
        // The production executor stores receipts with saveAndFlush (the flush makes a conflict surface inside its
        // transaction); both entry points write the same in-memory row.
        when(syncOperations.save(any())).thenAnswer(inv -> storeReceipt(inv.getArgument(0)));
        when(syncOperations.saveAndFlush(any())).thenAnswer(inv -> storeReceipt(inv.getArgument(0)));

        when(courseApi.findCourse(any())).thenAnswer(inv -> {
            UUID id = inv.getArgument(0);
            if (id.equals(course)) {
                return Optional.of(new CourseRef(course, "Java Spring Boot", "PUBLISHED", owner, "Owner", null));
            }
            if (id.equals(draftCourse)) {
                return Optional.of(new CourseRef(draftCourse, "Draft", "DRAFT", owner, "Owner", null));
            }
            return Optional.empty();
        });
        when(courseApi.findOrderedLessons(any())).thenReturn(lessons);
        when(courseApi.isCourseTeamMember(any(), any())).thenAnswer(inv -> owner.equals(inv.getArgument(1)));
        // A Mockito mock does not run the interface's default method, so the roles are stubbed explicitly.
        when(courseApi.courseRolesOf(any(), any())).thenAnswer(inv -> {
            if (!course.equals(inv.getArgument(0))) {
                return CourseRoles.NONE;
            }
            if (owner.equals(inv.getArgument(1))) {
                return CourseRoles.courseAdmin();
            }
            return assistant.equals(inv.getArgument(1)) ? CourseRoles.instructor(false) : CourseRoles.NONE;
        });
        when(courseApi.findCourses(any())).thenAnswer(inv -> {
            Map<UUID, CourseRef> r = new HashMap<>();
            for (Object id : inv.<Collection<?>>getArgument(0)) {
                r.put((UUID) id, new CourseRef((UUID) id, "Java Spring Boot", "PUBLISHED", owner, "Owner", null));
            }
            return r;
        });
        when(courseApi.findLessonMaterial(any(), any())).thenAnswer(inv -> {
            UUID courseId = inv.getArgument(0);
            UUID lessonId = inv.getArgument(1);
            boolean inCourse = course.equals(courseId) && lessons.stream().anyMatch(l -> l.lessonId().equals(lessonId));
            if (!inCourse) {
                return Optional.empty();
            }
            return Optional.of(materials.getOrDefault(lessonId, new LessonMaterial(lessonId, courseId, null, null)));
        });
        when(courseApi.findLessons(any())).thenAnswer(inv -> {
            Map<UUID, LessonRef> r = new HashMap<>();
            Collection<?> ids = inv.getArgument(0);
            lessons.stream().filter(l -> ids.contains(l.lessonId())).forEach(l -> r.put(l.lessonId(), l));
            return r;
        });
    }

    private SyncOperationEntity storeReceipt(SyncOperationEntity receipt) {
        syncRows.put(receipt.getId(), receipt);
        return receipt;
    }

    private EnrolmentEntity addEnrolment(EnrolmentEntity e) {
        if (!enrolmentRows.contains(e)) {
            enrolmentRows.add(e);
        }
        return e;
    }

    public long eventsOf(Class<?> type) {
        return events.stream().filter(type::isInstance).count();
    }
}

package com.project.online_platform.learning.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.course.LessonRef;
import com.project.online_platform.learning.EnrolmentProgress;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.repository.LessonProgressRepository;

/**
 * Progress of many enrolments at once, for lists and statistics (BR-LRN-01): completed lessons are counted in
 * {@code lesson_progress}, the total comes from the course's current lessons. A lesson removed from the course
 * is not counted (FR-LRN-13), the same rule as {@link LessonSequence}, so a list and a single-course view give the
 * same number.
 */
@Component
public class EnrolmentProgressCalculator {

    private final LessonProgressRepository progressRepository;
    private final CourseApi courseApi;

    public EnrolmentProgressCalculator(LessonProgressRepository progressRepository, CourseApi courseApi) {
        this.progressRepository = progressRepository;
        this.courseApi = courseApi;
    }

    public EnrolmentProgress of(EnrolmentEntity enrolment) {
        return of(List.of(enrolment)).get(enrolment.getId());
    }

    /** Enrolment id -> progress. */
    public Map<UUID, EnrolmentProgress> of(Collection<EnrolmentEntity> enrolments) {
        if (enrolments.isEmpty()) {
            return Map.of();
        }
        List<UUID> ids = enrolments.stream().map(EnrolmentEntity::getId).toList();
        Map<UUID, Set<UUID>> completedLessons = new HashMap<>();
        for (Object[] row : progressRepository.findCompletedLessons(ids)) {
            completedLessons.computeIfAbsent((UUID) row[0], k -> new HashSet<>()).add((UUID) row[1]);
        }
        Map<UUID, Set<UUID>> lessonsByCourse = new HashMap<>();
        Map<UUID, EnrolmentProgress> result = new HashMap<>();
        for (EnrolmentEntity e : enrolments) {
            Set<UUID> current = lessonsByCourse.computeIfAbsent(e.getCourseId(), c -> courseApi
                    .findOrderedLessons(c).stream().map(LessonRef::lessonId).collect(Collectors.toSet()));
            int done = (int) completedLessons.getOrDefault(e.getId(), Set.of()).stream().filter(current::contains)
                    .count();
            result.put(e.getId(), EnrolmentProgress.of(done, current.size()));
        }
        return result;
    }
}

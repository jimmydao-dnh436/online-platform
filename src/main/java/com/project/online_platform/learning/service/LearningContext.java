package com.project.online_platform.learning.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.entity.LessonProgressEntity;

/** Everything needed to answer one learner's request about one course. */
record LearningContext(
        EnrolmentEntity enrolment,
        Map<UUID, LessonProgressEntity> progressByLesson,
        LessonSequence sequence) {

    Optional<LessonProgressEntity> progressOf(UUID lessonId) {
        return Optional.ofNullable(progressByLesson.get(lessonId));
    }
}

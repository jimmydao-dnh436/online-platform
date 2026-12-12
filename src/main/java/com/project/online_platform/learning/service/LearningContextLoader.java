package com.project.online_platform.learning.service;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.entity.LessonProgressEntity;
import com.project.online_platform.learning.entity.LessonProgressStatus;
import com.project.online_platform.learning.exception.LearningErrors;
import com.project.online_platform.learning.repository.EnrolmentRepository;
import com.project.online_platform.learning.repository.LessonProgressRepository;
import com.project.online_platform.shared.security.rbac.AccessPolicy;
import com.project.online_platform.shared.security.rbac.Permission;
import com.project.online_platform.shared.security.rbac.RoleCode;

/** Loads an enrolment, the course's ordered lessons and the learner's progress. */
@Component
class LearningContextLoader {

    private final EnrolmentRepository enrolments;
    private final LessonProgressRepository progressRepository;
    private final CourseApi courseApi;
    private final LearningSettings settings;
    private final AccessPolicy policy;

    LearningContextLoader(EnrolmentRepository enrolments, LessonProgressRepository progressRepository,
            CourseApi courseApi, LearningSettings settings, AccessPolicy policy) {
        this.enrolments = enrolments;
        this.progressRepository = progressRepository;
        this.courseApi = courseApi;
        this.settings = settings;
        this.policy = policy;
    }

    /**
     * FR-LRN-11: only a user with an ACTIVE or COMPLETED enrolment may study. An enrolment is what makes the user a
     * STUDENT of the course, so the role's {@code learning:study} permission is checked next. With the default matrix
     * every student holds it and nothing changes; the check lets a later migration revoke studying with a data
     * change instead of a code change. The order matters: a user who is not enrolled still gets NOT_ENROLLED.
     */
    LearningContext loadForLearner(UUID userId, UUID courseId) {
        EnrolmentEntity enrolment = enrolments.findByUserIdAndCourseId(userId, courseId)
                .filter(EnrolmentEntity::grantsAccess)
                .orElseThrow(LearningErrors::notEnrolled);
        if (!policy.allows(Set.of(RoleCode.STUDENT), Permission.LEARNING_STUDY)) {
            throw LearningErrors.studyForbidden();
        }
        return load(enrolment);
    }

    LearningContext load(EnrolmentEntity enrolment) {
        Map<UUID, LessonProgressEntity> progress = new HashMap<>();
        for (LessonProgressEntity p : progressRepository.findByEnrolmentId(enrolment.getId())) {
            progress.put(p.getLessonId(), p);
        }
        Map<UUID, LessonProgressStatus> statuses = new HashMap<>();
        progress.forEach((lessonId, p) -> statuses.put(lessonId, p.getStatus()));
        LessonSequence sequence = LessonSequence.of(courseApi.findOrderedLessons(enrolment.getCourseId()), statuses,
                settings.sequentialUnlock());
        return new LearningContext(enrolment, progress, sequence);
    }
}

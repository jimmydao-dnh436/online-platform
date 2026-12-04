package com.project.online_platform.learning.service;

import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.EnrolmentProgress;
import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.dto.response.LearnerProgressItem;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.exception.LearningErrors;
import com.project.online_platform.learning.repository.EnrolmentRepository;
import com.project.online_platform.shared.contract.AccountAdministration;
import com.project.online_platform.shared.contract.UserAccountView;

/** UC-LRN-06 View learners' progress (FR-LRN-12, Could): only the course team of that course. */
@Service
@Transactional(readOnly = true)
public class CourseLearnersService {

    private final EnrolmentRepository enrolments;
    private final EnrolmentProgressCalculator progressCalculator;
    private final CourseApi courseApi;
    private final ObjectProvider<AccountAdministration> accounts;

    public CourseLearnersService(EnrolmentRepository enrolments, EnrolmentProgressCalculator progressCalculator,
            CourseApi courseApi, ObjectProvider<AccountAdministration> accounts) {
        this.enrolments = enrolments;
        this.progressCalculator = progressCalculator;
        this.courseApi = courseApi;
        this.accounts = accounts;
    }

    public Page<LearnerProgressItem> learners(UUID callerId, UUID courseId, EnrolmentStatus status, Pageable pageable) {
        courseApi.findCourse(courseId).orElseThrow(() -> LearningErrors.courseNotFound(courseId));
        if (!courseApi.isCourseTeamMember(courseId, callerId)) {
            throw LearningErrors.notCourseTeam();
        }
        Page<EnrolmentEntity> page = status == null ? enrolments.findByCourse(courseId, pageable)
                : enrolments.findByCourseAndStatus(courseId, status, pageable);
        Map<UUID, EnrolmentProgress> progress = progressCalculator.of(page.getContent());
        AccountAdministration accountApi = accounts.getIfAvailable();
        return page.map(e -> {
            EnrolmentProgress p = progress.get(e.getId());
            return new LearnerProgressItem(e.getUserId(), nameOf(accountApi, e.getUserId()), e.getStatus(),
                    p.percent(), p.completedLessons(), p.totalLessons(), e.getEnrolledAt(), e.getLastAccessedAt(),
                    e.getCompletedAt());
        });
    }

    /** One lookup per row: a page has at most 50 learners. */
    private static String nameOf(AccountAdministration accountApi, UUID userId) {
        if (accountApi == null) {
            return null;
        }
        return accountApi.findUser(userId).map(UserAccountView::displayName).orElse(null);
    }
}

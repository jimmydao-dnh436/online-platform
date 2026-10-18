package com.project.online_platform.learning.service;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.course.CourseApi;
import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.dto.response.LearnerProgressItem;
import com.project.online_platform.learning.exception.LearningErrors;
import com.project.online_platform.learning.repository.EnrolmentRepository;

/** UC-LRN-06 View learners' progress (FR-LRN-12, Could): only the course team of that course. */
@Service
@Transactional(readOnly = true)
public class CourseLearnersService {

    private final EnrolmentRepository enrolments;
    private final CourseApi courseApi;

    public CourseLearnersService(EnrolmentRepository enrolments, CourseApi courseApi) {
        this.enrolments = enrolments;
        this.courseApi = courseApi;
    }

    public Page<LearnerProgressItem> learners(UUID callerId, UUID courseId, EnrolmentStatus status, Pageable pageable) {
        courseApi.findCourse(courseId).orElseThrow(() -> LearningErrors.courseNotFound(courseId));
        if (!courseApi.isCourseTeamMember(courseId, callerId)) {
            throw LearningErrors.notCourseTeam();
        }
        var page = status == null ? enrolments.findByCourse(courseId, pageable)
                : enrolments.findByCourseAndStatus(courseId, status, pageable);
        return page.map(e -> new LearnerProgressItem(e.getUserId(), e.getStatus(), e.getProgressPercent(),
                e.getCompletedLessons(), e.getTotalLessons(), e.getEnrolledAt(), e.getLastAccessedAt(),
                e.getCompletedAt()));
    }
}

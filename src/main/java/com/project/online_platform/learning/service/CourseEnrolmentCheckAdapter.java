package com.project.online_platform.learning.service;

import java.util.UUID;

import org.springframework.stereotype.Component;

import com.project.online_platform.course.CourseEnrolmentCheck;
import com.project.online_platform.learning.entity.EnrolmentEntity;
import com.project.online_platform.learning.repository.EnrolmentRepository;

/** Answers the Course module's question about enrolments, so Course needs no dependency on Learning. */
@Component
class CourseEnrolmentCheckAdapter implements CourseEnrolmentCheck {

    private final EnrolmentRepository enrolments;

    CourseEnrolmentCheckAdapter(EnrolmentRepository enrolments) {
        this.enrolments = enrolments;
    }

    @Override
    public boolean isEnrolled(UUID courseId, UUID userId) {
        return enrolments.findByUserIdAndCourseId(userId, courseId).map(EnrolmentEntity::grantsAccess).orElse(false);
    }
}

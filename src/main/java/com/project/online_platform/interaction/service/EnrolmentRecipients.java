package com.project.online_platform.interaction.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.learning.EnrolmentStatus;
import com.project.online_platform.learning.EnrolmentSummary;
import com.project.online_platform.learning.LearningApi;

/** Learners who should receive course announcements and deadline reminders. */
@Service
@Transactional(readOnly = true)
public class EnrolmentRecipients {

    private static final int BATCH_SIZE = 200;

    private final LearningApi learningApi;

    public EnrolmentRecipients(LearningApi learningApi) {
        this.learningApi = learningApi;
    }

    public List<UUID> ofCourse(UUID courseId) {
        Set<UUID> userIds = new LinkedHashSet<>();
        collect(courseId, EnrolmentStatus.ACTIVE, userIds);
        collect(courseId, EnrolmentStatus.COMPLETED, userIds);
        return List.copyOf(userIds);
    }

    private void collect(UUID courseId, EnrolmentStatus status, Set<UUID> userIds) {
        Pageable pageable = PageRequest.of(0, BATCH_SIZE);
        while (true) {
            Page<EnrolmentSummary> page = learningApi.findCourseEnrolments(courseId, status, pageable);
            page.forEach(enrolment -> userIds.add(enrolment.userId()));
            if (!page.hasNext()) {
                return;
            }
            pageable = PageRequest.of(page.getNumber() + 1, page.getSize());
        }
    }
}

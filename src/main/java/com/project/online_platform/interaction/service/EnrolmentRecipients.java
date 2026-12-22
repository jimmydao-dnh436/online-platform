package com.project.online_platform.interaction.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.learning.LearningApi;
import com.project.online_platform.user.UserApi;

/** Learners who should receive course announcements and deadline reminders. */
@Service
@Transactional(readOnly = true)
public class EnrolmentRecipients {

    private final LearningApi learningApi;
    private final UserApi userApi;

    public EnrolmentRecipients(LearningApi learningApi, UserApi userApi) {
        this.learningApi = learningApi;
        this.userApi = userApi;
    }

    /**
     * Learners with an ACTIVE or COMPLETED enrolment whose account is still usable. Locked and deleted accounts are
     * dropped, because they cannot sign in to read the notification. The enrolment order is kept.
     */
    public List<UUID> ofCourse(UUID courseId) {
        List<UUID> userIds = learningApi.findEnrolledUserIds(courseId);
        Set<UUID> active = userApi.activeUserIds(userIds);
        return userIds.stream().filter(active::contains).toList();
    }
}

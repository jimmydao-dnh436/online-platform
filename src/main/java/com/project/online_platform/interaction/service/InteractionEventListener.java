package com.project.online_platform.interaction.service;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import com.project.online_platform.admin.AdminEvents;
import com.project.online_platform.learning.LearningEvents;

/** Turns events of other modules into in-app notifications (FR-INT-07, BR-INT-03). */
@Component
class InteractionEventListener {

    private final NotificationService notifications;

    InteractionEventListener(NotificationService notifications) {
        this.notifications = notifications;
    }

    @ApplicationModuleListener
    void onCourseHidden(AdminEvents.CourseHiddenByAdmin event) {
        notifications.notifyCourseHidden(event.ownerId(), event.courseId(), event.reason());
    }

    @ApplicationModuleListener
    void onAccountStatusChanged(AdminEvents.AccountStatusChanged event) {
        notifications.notifyAccountStatus(event.userId(), event.newStatus());
    }

    @ApplicationModuleListener
    void onCourseCompleted(LearningEvents.CourseCompleted event) {
        notifications.notifyCourseCompleted(event.userId(), event.courseId());
    }
}

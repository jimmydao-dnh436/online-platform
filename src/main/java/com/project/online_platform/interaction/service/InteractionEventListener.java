package com.project.online_platform.interaction.service;

import java.time.Instant;
import java.util.UUID;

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

    /*
     * Modulith delivers each event at least once, so a listener can see the same event twice (it committed but the
     * publication was not marked completed). The key is built from the event's own content, which a replay
     * reproduces exactly, and includes occurredAt so that a later, genuinely new event (a course hidden again
     * after a restore, an account locked again) is still notified.
     */

    @ApplicationModuleListener
    void onCourseHidden(AdminEvents.CourseHiddenByAdmin event) {
        notifications.notifyCourseHidden(event.ownerId(), event.courseId(), event.reason(),
                key("course-hidden", event.courseId(), event.occurredAt()));
    }

    @ApplicationModuleListener
    void onAccountStatusChanged(AdminEvents.AccountStatusChanged event) {
        notifications.notifyAccountStatus(event.userId(), event.newStatus(),
                key("account-status", event.userId(), event.occurredAt()));
    }

    @ApplicationModuleListener
    void onCourseCompleted(LearningEvents.CourseCompleted event) {
        notifications.notifyCourseCompleted(event.userId(), event.courseId(),
                key("course-completed", event.enrolmentId(), event.occurredAt()));
    }

    private static String key(String kind, UUID subjectId, Instant occurredAt) {
        return kind + ":" + subjectId + ":" + occurredAt;
    }
}

package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.interaction.dto.request.UpdateNotificationPreferencesRequest;
import com.project.online_platform.interaction.dto.response.NotificationPreferenceResponse;
import com.project.online_platform.interaction.dto.response.NotificationResponse;
import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.ContentReportEntity;
import com.project.online_platform.interaction.entity.CourseAnnouncementEntity;
import com.project.online_platform.interaction.entity.DeadlineReminderEntity;
import com.project.online_platform.interaction.entity.NotificationEntity;
import com.project.online_platform.interaction.entity.NotificationPreferenceEntity;
import com.project.online_platform.interaction.entity.NotificationType;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.NotificationPreferenceRepository;
import com.project.online_platform.interaction.repository.NotificationRepository;

/** FR-INT-07, FR-INT-08, FR-INT-10, FR-INT-12: create and read notifications. */
@Service
@Transactional
public class NotificationService {

    private static final int MESSAGE_MAX_LENGTH = 1000;
    private static final int TITLE_MAX_LENGTH = 200;
    private static final int EXCERPT_LENGTH = 200;

    private final NotificationRepository notifications;
    private final NotificationPreferenceRepository preferences;
    private final EmailNotifier emailNotifier;
    private final Clock clock;

    public NotificationService(NotificationRepository notifications, NotificationPreferenceRepository preferences,
            EmailNotifier emailNotifier, Clock clock) {
        this.notifications = notifications;
        this.preferences = preferences;
        this.emailNotifier = emailNotifier;
        this.clock = clock;
    }

    public void notifyCommentReply(CommentEntity reply, CommentEntity parent) {
        if (parent.getAuthorId().equals(reply.getAuthorId())) {
            return;
        }
        notify(parent.getAuthorId(), NotificationType.COMMENT_REPLY, "New reply to your comment",
                excerpt(reply.getContent()), discussionLink(reply), reply.getId());
    }

    public void notifyCommentRemoved(CommentEntity comment, UUID actorId, String reason) {
        if (comment.getAuthorId().equals(actorId)) {
            return;
        }
        notify(comment.getAuthorId(), NotificationType.COMMENT_REMOVED, "Your comment was removed",
                reason == null ? "A moderator removed your comment." : reason, null, comment.getId());
    }

    public void notifyReportResolved(ContentReportEntity report, boolean removed) {
        String title = removed ? "Your report was resolved" : "Your report was reviewed";
        String message = removed ? "The reported comment was removed." : "The reported comment stays online.";
        notify(report.getReporterId(), NotificationType.REPORT_RESOLVED, title, message, null, report.getId());
    }

    public void notifyCourseAnnouncement(UUID userId, CourseAnnouncementEntity announcement) {
        NotificationPreferenceEntity userPreferences = preferencesOf(userId);
        if (!userPreferences.isCourseAnnouncementsEnabled()) {
            return;
        }
        deliver(userId, userPreferences, NotificationType.COURSE_ANNOUNCEMENT, announcement.getTitle(),
                excerpt(announcement.getContent()), "/courses/" + announcement.getCourseId() + "/announcements",
                announcement.getId());
    }

    public void notifyDeadline(UUID userId, DeadlineReminderEntity reminder) {
        NotificationPreferenceEntity userPreferences = preferencesOf(userId);
        if (!userPreferences.isDeadlineRemindersEnabled()) {
            return;
        }
        deliver(userId, userPreferences, NotificationType.DEADLINE_REMINDER,
                "Deadline approaching: " + reminder.getTitle(),
                "Due at " + reminder.getDueAt(), "/courses/" + reminder.getCourseId() + "/deadlines",
                reminder.getId());
    }

    public void notifyCourseHidden(UUID ownerId, UUID courseId, String reason) {
        notify(ownerId, NotificationType.COURSE_HIDDEN, "Your course was hidden",
                reason == null ? "An administrator hid your course." : reason,
                "/courses/" + courseId, courseId);
    }

    public void notifyCourseCompleted(UUID userId, UUID courseId) {
        notify(userId, NotificationType.COURSE_COMPLETED, "Course completed",
                "You completed the course.", "/courses/" + courseId, courseId);
    }

    public void notifyAccountStatus(UUID userId, String newStatus) {
        notify(userId, NotificationType.ACCOUNT_STATUS, "Account status changed",
                "Your account is now " + newStatus + ".", "/profile", null);
    }

    public void notify(UUID userId, NotificationType type, String title, String message, String link,
            UUID referenceId) {
        deliver(userId, preferencesOf(userId), type, title, message, link, referenceId);
    }

    private void deliver(UUID userId, NotificationPreferenceEntity userPreferences, NotificationType type,
            String title, String message, String link, UUID referenceId) {
        Instant now = clock.instant();
        String safeTitle = truncate(title, TITLE_MAX_LENGTH);
        String safeMessage = truncate(message, MESSAGE_MAX_LENGTH);
        if (userPreferences.isInAppEnabled()) {
            notifications.save(NotificationEntity.create(userId, type, safeTitle, safeMessage, link, referenceId,
                    now));
        }
        if (userPreferences.isEmailEnabled()) {
            emailNotifier.send(userId, safeTitle, safeMessage == null ? "" : safeMessage);
        }
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> list(UUID userId, boolean unreadOnly, Pageable pageable) {
        Page<NotificationEntity> page = unreadOnly
                ? notifications.findByUserIdAndReadAtIsNullOrderByCreatedAtDesc(userId, pageable)
                : notifications.findByUserIdOrderByCreatedAtDesc(userId, pageable);
        return page.map(NotificationResponse::from);
    }

    @Transactional(readOnly = true)
    public long unreadCount(UUID userId) {
        return notifications.countByUserIdAndReadAtIsNull(userId);
    }

    public NotificationResponse markRead(UUID userId, UUID notificationId) {
        NotificationEntity notification = notifications.findById(notificationId)
                .filter(candidate -> candidate.getUserId().equals(userId))
                .orElseThrow(InteractionErrors::notificationNotFound);
        notification.markRead(clock.instant());
        return NotificationResponse.from(notification);
    }

    public int markAllRead(UUID userId) {
        return notifications.markAllRead(userId, clock.instant());
    }

    @Transactional(readOnly = true)
    public NotificationPreferenceResponse getPreferences(UUID userId) {
        return NotificationPreferenceResponse.from(preferencesOf(userId));
    }

    public NotificationPreferenceResponse updatePreferences(UUID userId,
            UpdateNotificationPreferencesRequest request) {
        NotificationPreferenceEntity current = preferences.findById(userId)
                .orElseGet(() -> NotificationPreferenceEntity.defaults(userId, clock.instant()));
        current.update(
                request.inApp() == null ? current.isInAppEnabled() : request.inApp(),
                request.email() == null ? current.isEmailEnabled() : request.email(),
                request.deadlineReminders() == null ? current.isDeadlineRemindersEnabled() : request.deadlineReminders(),
                request.courseAnnouncements() == null ? current.isCourseAnnouncementsEnabled()
                        : request.courseAnnouncements(),
                clock.instant());
        return NotificationPreferenceResponse.from(preferences.save(current));
    }

    private NotificationPreferenceEntity preferencesOf(UUID userId) {
        return preferences.findById(userId)
                .orElseGet(() -> NotificationPreferenceEntity.defaults(userId, clock.instant()));
    }

    private static String discussionLink(CommentEntity comment) {
        return "/courses/" + comment.getCourseId() + "/lessons/" + comment.getLessonId() + "/discussion";
    }

    private static String excerpt(String text) {
        return truncate(text, EXCERPT_LENGTH);
    }

    private static String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - 1) + "…";
    }
}

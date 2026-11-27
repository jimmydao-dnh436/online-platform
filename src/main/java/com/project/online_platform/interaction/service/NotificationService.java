package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.interaction.dto.response.NotificationResponse;
import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.ContentReportEntity;
import com.project.online_platform.interaction.entity.CourseAnnouncementEntity;
import com.project.online_platform.interaction.entity.DeadlineReminderEntity;
import com.project.online_platform.interaction.entity.NotificationEntity;
import com.project.online_platform.interaction.entity.NotificationType;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.NotificationRepository;

import lombok.RequiredArgsConstructor;

/** FR-INT-07, FR-INT-08, FR-INT-10, FR-INT-12: create and read notifications. */
@Service
@Transactional
@RequiredArgsConstructor 
public class NotificationService {

    private static final int MESSAGE_MAX_LENGTH = 1000;
    private static final int TITLE_MAX_LENGTH = 200;
    private static final int EXCERPT_LENGTH = 200;

    private final NotificationRepository notifications;
    private final Clock clock;

    public void notifyCommentReply(CommentEntity reply, CommentEntity parent) {
        if (parent.getAuthorId().equals(reply.getAuthorId())) {
            return;
        }
        deliver(parent.getAuthorId(), NotificationType.COMMENT_REPLY, "New reply to your comment",
                excerpt(reply.getContent()), discussionLink(reply), reply.getId());
    }

    public void notifyCommentRemoved(CommentEntity comment, UUID actorId, String reason) {
        if (comment.getAuthorId().equals(actorId)) {
            return;
        }
        deliver(comment.getAuthorId(), NotificationType.COMMENT_REMOVED, "Your comment was removed",
                reason == null ? "A moderator removed your comment." : reason, null, comment.getId());
    }

    public void notifyReportResolved(ContentReportEntity report, boolean removed) {
        String title = removed ? "Your report was resolved" : "Your report was reviewed";
        String message = removed ? "The reported comment was removed." : "The reported comment stays online.";
        deliver(report.getReporterId(), NotificationType.REPORT_RESOLVED, title, message, null, report.getId());
    }

    public void notifyCourseAnnouncement(UUID userId, CourseAnnouncementEntity announcement) {
        deliver(userId, NotificationType.COURSE_ANNOUNCEMENT, announcement.getTitle(),
                excerpt(announcement.getContent()), "/courses/" + announcement.getCourseId() + "/announcements",
                announcement.getId());
    }

    public void notifyDeadline(UUID userId, DeadlineReminderEntity reminder) {
        deliver(userId, NotificationType.DEADLINE_REMINDER,
                "Deadline approaching: " + reminder.getTitle(),
                "Due at " + reminder.getDueAt(), "/courses/" + reminder.getCourseId() + "/deadlines",
                reminder.getId());
    }

    public void notifyCourseHidden(UUID ownerId, UUID courseId, String reason) {
        deliver(ownerId, NotificationType.COURSE_HIDDEN, "Your course was hidden",
                reason == null ? "An administrator hid your course." : reason,
                "/courses/" + courseId, courseId);
    }

    public void notifyCourseCompleted(UUID userId, UUID courseId) {
        deliver(userId, NotificationType.COURSE_COMPLETED, "Course completed",
                "You completed the course.", "/courses/" + courseId, courseId);
    }

    public void notifyAccountStatus(UUID userId, String newStatus) {
        deliver(userId, NotificationType.ACCOUNT_STATUS, "Account status changed",
                "Your account is now " + newStatus + ".", "/profile", null);
    }

    
    private void deliver(UUID userId, NotificationType type,
        String title, String message, String link, UUID referenceId) {
        Instant now = clock.instant();
        String safeTitle = truncate(title, TITLE_MAX_LENGTH);
        String safeMessage = truncate(message, MESSAGE_MAX_LENGTH);

        notifications.save(NotificationEntity.create(userId, type, safeTitle, safeMessage, link, referenceId, now));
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
    
    //============================================================================
    //=================== PRIVATE SUPPORT METHODS ==============================
    //============================================================================

    private static String discussionLink(CommentEntity comment) {
        return "/courses/" + comment.getCourseId() + "/lessons/" + comment.getLessonId() + "/discussion";
    }

    private static String excerpt(String text) {
        return truncate(text, EXCERPT_LENGTH);
    }

    /**
     * Assure that the text length does not exceed the max length
     * @param text
     * @param maxLength
     * @return
     */
    private static String truncate(String text, int maxLength) {
        if (text == null || text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength - 1) + "…";
    }
}

package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.project.online_platform.interaction.dto.response.NotificationResponse;
import com.project.online_platform.interaction.entity.CommentEntity;
import com.project.online_platform.interaction.entity.ContentReportEntity;
import com.project.online_platform.interaction.entity.CourseAnnouncementEntity;
import com.project.online_platform.interaction.entity.NotificationEntity;
import com.project.online_platform.interaction.entity.NotificationType;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.DeadlineReminderClaims;
import com.project.online_platform.interaction.repository.DeadlineReminderClaims.ClaimedReminder;
import com.project.online_platform.interaction.repository.NotificationInserts;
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
    private final DeadlineReminderClaims deadlineClaims;
    private final NotificationInserts inserts;
    private final Clock clock;
    private final NotificationPreferenceGate preferences;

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

    /**
     * One COURSE_ANNOUNCEMENT notification per recipient who has not switched announcements off, written with a single
     * {@code saveAll} so Hibernate can group the INSERTs into JDBC batches ({@code hibernate.jdbc.batch_size}) instead
     * of one round trip per learner. Users who enabled email also get an email copy after the transaction commits.
     */
    public void notifyCourseAnnouncement(Collection<UUID> userIds, CourseAnnouncementEntity announcement) {
        Instant now = clock.instant();
        String title = truncate(announcement.getTitle(), TITLE_MAX_LENGTH);
        String message = excerpt(announcement.getContent());
        String link = "/courses/" + announcement.getCourseId() + "/announcements";
        NotificationPreferenceGate.Audience audience =
                preferences.audienceFor(userIds, NotificationType.COURSE_ANNOUNCEMENT);
        List<NotificationEntity> batch = audience.recipients().stream()
                .map(userId -> NotificationEntity.create(userId, NotificationType.COURSE_ANNOUNCEMENT, title,
                        message, link, announcement.getId(), now))
                .toList();
        notifications.saveAll(batch);
        preferences.emailAfterCommit(audience, NotificationType.COURSE_ANNOUNCEMENT, title, message, link);
    }

    /**
     * Writes the DEADLINE_REMINDER notifications of one reminder for the users who have not switched deadline
     * reminders off. Idempotent: a user who already has a notification for this reminder is skipped by the database
     * (unique index), so a retried reminder never notifies twice.
     *
     * @return how many notifications were newly created
     */
    public int notifyDeadline(Collection<UUID> userIds, ClaimedReminder reminder) {
        NotificationPreferenceGate.Audience audience =
                preferences.audienceFor(userIds, NotificationType.DEADLINE_REMINDER);
        String title = truncate("Deadline approaching: " + reminder.title(), TITLE_MAX_LENGTH);
        String message = "Due at " + reminder.dueAt();
        String link = "/courses/" + reminder.courseId() + "/deadlines";
        int created = deadlineClaims.insertNotifications(audience.recipients(), reminder.id(), title, message, link,
                clock.instant());
        preferences.emailAfterCommit(audience, NotificationType.DEADLINE_REMINDER, title, message, link);
        return created;
    }

    /*
     * The three methods below are called by InteractionEventListener. Each gets the key of the event that caused it
     * and stores it, so a redelivered event (Modulith is at-least-once) does not create a second notification.
     */

    public void notifyCourseHidden(UUID ownerId, UUID courseId, String reason, String eventKey) {
        deliverOnce(ownerId, NotificationType.COURSE_HIDDEN, "Your course was hidden",
                reason == null ? "An administrator hid your course." : reason,
                "/courses/" + courseId, courseId, eventKey);
    }

    public void notifyCourseCompleted(UUID userId, UUID courseId, String eventKey) {
        deliverOnce(userId, NotificationType.COURSE_COMPLETED, "Course completed",
                "You completed the course.", "/courses/" + courseId, courseId, eventKey);
    }

    public void notifyAccountStatus(UUID userId, String newStatus, String eventKey) {
        deliverOnce(userId, NotificationType.ACCOUNT_STATUS, "Account status changed",
                "Your account is now " + newStatus + ".", "/profile", null, eventKey);
    }

    private void deliverOnce(UUID userId, NotificationType type, String title, String message, String link,
            UUID referenceId, String eventKey) {
        inserts.insertOnce(userId, type.name(), truncate(title, TITLE_MAX_LENGTH),
                truncate(message, MESSAGE_MAX_LENGTH), link, referenceId, eventKey, clock.instant());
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

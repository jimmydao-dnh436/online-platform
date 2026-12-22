package com.project.online_platform.interaction.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.project.online_platform.interaction.dto.request.CreateDeadlineReminderRequest;
import com.project.online_platform.interaction.dto.request.UpdateDeadlineReminderRequest;
import com.project.online_platform.interaction.dto.response.DeadlineReminderResponse;
import com.project.online_platform.interaction.entity.DeadlineReminderEntity;
import com.project.online_platform.interaction.exception.InteractionErrors;
import com.project.online_platform.interaction.repository.DeadlineReminderClaims;
import com.project.online_platform.interaction.repository.DeadlineReminderClaims.ClaimedReminder;
import com.project.online_platform.interaction.repository.DeadlineReminderRepository;
import com.project.online_platform.shared.error.ApiException;

/**
 * FR-INT-09: the course team sets a deadline and learners receive a reminder 24 hours before it.
 * <p>
 * The hourly scan is safe to run on several instances, or twice at once, without notifying anyone twice:
 * <ol>
 *   <li><b>Claim</b>: one short transaction runs {@code UPDATE ... WHERE id IN (SELECT ... FOR UPDATE SKIP LOCKED)
 *       RETURNING}. Rows locked by a concurrent scan are skipped, so each reminder goes to exactly one scan.</li>
 *   <li><b>Deliver</b>: every claimed reminder gets its own transaction (notifications + {@code reminded_at}). If
 *       it fails, only that reminder rolls back; the others, already committed, are not sent again.</li>
 *   <li><b>Recover</b>: a reminder whose claim is older than {@link #STALE_CLAIM} and that was never marked
 *       reminded (crashed or failed worker, or a course that was HIDDEN) is claimed again. Notifications are inserted with
 *       {@code ON CONFLICT DO NOTHING} on a unique index, so the retry does not duplicate any that were stored.</li>
 * </ol>
 * Go equivalent: a worker that does {@code SELECT ... FOR UPDATE SKIP LOCKED} as a job-queue pop, then processes
 * each job in its own {@code BeginTx}.
 */
@Service
public class DeadlineReminderService {

    private static final Logger log = LoggerFactory.getLogger(DeadlineReminderService.class);

    private static final Duration REMINDER_WINDOW = Duration.ofHours(24);
    /** A claim older than this with no {@code reminded_at} is treated as abandoned. */
    static final Duration STALE_CLAIM = Duration.ofMinutes(15);
    private static final int CLAIM_BATCH_SIZE = 50;

    private final DeadlineReminderRepository reminders;
    private final DeadlineReminderClaims claims;
    private final DiscussionAccess access;
    private final EnrolmentRecipients recipients;
    private final NotificationService notifications;
    private final Clock clock;
    /** A deadline closer than one scan interval could pass before any scan sees it. */
    private final Duration scanInterval;
    /** Each execute() runs in its own new transaction: one for the claim, one per delivered reminder. */
    private final TransactionTemplate requiresNew;

    public DeadlineReminderService(DeadlineReminderRepository reminders, DeadlineReminderClaims claims,
            DiscussionAccess access, EnrolmentRecipients recipients, NotificationService notifications, Clock clock,
            PlatformTransactionManager transactionManager,
            @Value("${app.interaction.deadline-scan-ms:3600000}") long scanIntervalMs) {
        this.scanInterval = Duration.ofMillis(scanIntervalMs);
        this.reminders = reminders;
        this.claims = claims;
        this.access = access;
        this.recipients = recipients;
        this.notifications = notifications;
        this.clock = clock;
        // The claim must commit before delivery starts so other instances see it, and each delivery needs a
        // transaction of its own. REQUIRES_NEW also stays correct if a caller already has one open.
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
    }

    @Transactional
    public DeadlineReminderResponse create(UUID userId, UUID courseId, CreateDeadlineReminderRequest request) {
        access.requireCourseManager(userId, courseId);
        requireNotHidden(courseId);
        Instant now = clock.instant();
        requireEnoughLead(request.dueAt(), now);
        DeadlineReminderEntity reminder = reminders.save(DeadlineReminderEntity.create(
                courseId, userId, request.title().trim(), request.dueAt(), now));
        return DeadlineReminderResponse.from(reminder);
    }

    @Transactional(readOnly = true)
    public Page<DeadlineReminderResponse> list(UUID userId, UUID courseId, Pageable pageable) {
        access.requireCourseManager(userId, courseId);
        return reminders.findByCourseIdOrderByDueAtDesc(courseId, pageable).map(DeadlineReminderResponse::from);
    }

    /** Changes the title and/or due date of a reminder that has not been sent; 409 once learners were reminded. */
    @Transactional
    public DeadlineReminderResponse update(UUID userId, UUID courseId, UUID reminderId,
            UpdateDeadlineReminderRequest request) {
        access.requireCourseManager(userId, courseId);
        requireNotHidden(courseId);
        if (request.dueAt() != null) {
            requireEnoughLead(request.dueAt(), clock.instant());
        }
        String title = request.title() == null ? null : request.title().trim();
        if (reminders.updateIfNotSent(reminderId, courseId, title, request.dueAt()) == 0) {
            throw notChangeable(reminderId, courseId);
        }
        return DeadlineReminderResponse.from(reminders.findByIdAndCourseId(reminderId, courseId).orElseThrow());
    }

    /** Deletes a reminder that has not been sent; 409 once learners were reminded. */
    @Transactional
    public void delete(UUID userId, UUID courseId, UUID reminderId) {
        access.requireCourseManager(userId, courseId);
        if (reminders.deleteIfNotSent(reminderId, courseId) == 0) {
            throw notChangeable(reminderId, courseId);
        }
    }

    /** A hidden course takes no new or edited reminder; deleting one stays allowed. */
    private void requireNotHidden(UUID courseId) {
        if (access.isHidden(courseId)) {
            throw InteractionErrors.noReminderWhileHidden();
        }
    }

    private void requireEnoughLead(Instant dueAt, Instant now) {
        if (!dueAt.isAfter(now)) {
            throw InteractionErrors.invalidDeadline("must be in the future");
        }
        if (!dueAt.isAfter(now.plus(scanInterval))) {
            throw InteractionErrors.deadlineTooSoon(scanInterval.toSeconds());
        }
    }

    /** The guarded statement changed nothing: either there is no such reminder in this course, or it was sent. */
    private ApiException notChangeable(UUID reminderId, UUID courseId) {
        return reminders.findByIdAndCourseId(reminderId, courseId).isPresent()
                ? InteractionErrors.deadlineReminderAlreadySent()
                : InteractionErrors.deadlineReminderNotFound();
    }

    /** Hourly scan: everything due in the next 24 hours is announced once. */
    @Scheduled(fixedDelayString = "${app.interaction.deadline-scan-ms:3600000}",
            initialDelayString = "${app.interaction.deadline-initial-delay-ms:60000}")
    public void sendDueSoonReminders() {
        scan();
    }

    /**
     * One scan.
     *
     * @return how many reminders were delivered by this call (failed ones are not counted)
     */
    int scan() {
        Instant now = clock.instant();
        Instant until = now.plus(REMINDER_WINDOW);
        Instant staleBefore = now.minus(STALE_CLAIM);
        int delivered = 0;
        while (true) {
            List<ClaimedReminder> claimed = requiresNew.execute(
                    status -> claims.claimDue(now, until, staleBefore, CLAIM_BATCH_SIZE));
            if (claimed == null || claimed.isEmpty()) {
                return delivered;
            }
            for (ClaimedReminder reminder : claimed) {
                try {
                    if (Boolean.TRUE.equals(requiresNew.execute(status -> deliver(reminder.id(), now, until)))) {
                        delivered++;
                    }
                } catch (RuntimeException e) {
                    // It stays claimed and unreminded, so the claim query will not return it again in this scan
                    // and it is retried once its claim goes stale. The next reminder is not affected.
                    log.error("Deadline reminder {} could not be delivered; it will be retried after its claim goes stale",
                            reminder.id(), e);
                }
            }
        }
    }

    /**
     * Delivers the reminder as it is now, not as it was claimed. Nothing is sent, and the reminder is not marked, when
     * it was deleted, moved out of the window, or its course is HIDDEN; the last two are looked at again once the claim
     * is stale.
     */
    private boolean deliver(UUID reminderId, Instant now, Instant until) {
        ClaimedReminder reminder = claims.lockUnsent(reminderId)
                .filter(current -> !current.dueAt().isBefore(now) && !current.dueAt().isAfter(until))
                .orElse(null);
        if (reminder == null || access.isHidden(reminder.courseId())) {
            return false;
        }
        List<UUID> learners = recipients.ofCourse(reminder.courseId());
        notifications.notifyDeadline(learners, reminder);
        claims.markReminded(reminder.id(), now);
        return true;
    }
}

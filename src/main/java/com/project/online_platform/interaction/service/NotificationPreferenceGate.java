package com.project.online_platform.interaction.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.project.online_platform.interaction.entity.NotificationPreferenceEntity;
import com.project.online_platform.interaction.entity.NotificationType;
import com.project.online_platform.interaction.repository.NotificationPreferenceRepository;

/**
 * Applies the users' notification preferences (FR-INT-10) when a DEADLINE_REMINDER or COURSE_ANNOUNCEMENT is created:
 * who still wants it, and who also wants it by email. Other notification types are not switchable and never pass here.
 */
@Component
public class NotificationPreferenceGate {

    private static final Logger log = LoggerFactory.getLogger(NotificationPreferenceGate.class);
    /** Keeps the IN list of one query far below PostgreSQL's limit of bind parameters. */
    private static final int LOOKUP_BATCH = 500;

    /** @param recipients users who get the in-app notification; @param emailRecipients those of them who want email too */
    public record Audience(List<UUID> recipients, List<UUID> emailRecipients) {
    }

    private final NotificationPreferenceRepository preferences;
    private final EmailNotifier email;

    public NotificationPreferenceGate(NotificationPreferenceRepository preferences, EmailNotifier email) {
        this.preferences = preferences;
        this.email = email;
    }

    /** Drops the users who switched this type off; a user without a stored row has the defaults (on, no email). */
    public Audience audienceFor(Collection<UUID> userIds, NotificationType type) {
        List<UUID> all = List.copyOf(userIds);
        Map<UUID, NotificationPreferenceEntity> stored = new HashMap<>();
        for (int from = 0; from < all.size(); from += LOOKUP_BATCH) {
            List<UUID> chunk = all.subList(from, Math.min(from + LOOKUP_BATCH, all.size()));
            preferences.findAllById(chunk).forEach(row -> stored.put(row.getUserId(), row));
        }
        List<UUID> recipients = new ArrayList<>();
        List<UUID> emailRecipients = new ArrayList<>();
        for (UUID userId : all) {
            NotificationPreferenceEntity row = stored.get(userId);
            if (row != null && !wants(row, type)) {
                continue;
            }
            recipients.add(userId);
            if (row != null && row.isEmailEnabled()) {
                emailRecipients.add(userId);
            }
        }
        return new Audience(recipients, emailRecipients);
    }

    /** Sends the email copy once the current transaction has committed (at once when there is none). */
    public void emailAfterCommit(Audience audience, NotificationType type, String title, String message, String link) {
        if (audience.emailRecipients().isEmpty()) {
            return;
        }
        Runnable send = () -> {
            try {
                email.send(type, audience.emailRecipients(), title, message, link);
            } catch (RuntimeException e) {
                // The in-app notification is already saved; a failed email must not undo or fail it.
                log.warn("Email notification {} failed for {} recipient(s)", type, audience.emailRecipients().size(), e);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    send.run();
                }
            });
        } else {
            send.run();
        }
    }

    private static boolean wants(NotificationPreferenceEntity row, NotificationType type) {
        return switch (type) {
            case DEADLINE_REMINDER -> row.isDeadlineReminders();
            case COURSE_ANNOUNCEMENT -> row.isCourseAnnouncements();
            default -> true;
        };
    }
}

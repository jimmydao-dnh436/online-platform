package com.project.online_platform.interaction.service;

import java.util.Collection;
import java.util.UUID;

import com.project.online_platform.interaction.entity.NotificationType;

/**
 * Sends the email copy of a notification to users who switched email on (FR-INT-10). Called only after the
 * notification transaction committed, so a rolled-back notification never produces an email, and a failure here
 * never undoes the in-app notification. The recipients are user ids: an implementation that really sends mail looks
 * the addresses up itself (through the User module's public API).
 */
public interface EmailNotifier {

    void send(NotificationType type, Collection<UUID> userIds, String title, String message, String link);
}

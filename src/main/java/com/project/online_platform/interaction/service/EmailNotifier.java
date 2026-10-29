package com.project.online_platform.interaction.service;

import java.util.UUID;

/**
 * Email channel of notifications (FR-INT-12). The auth module does not expose email addresses yet,
 * so the default implementation logs the message; a mail adapter can replace this bean later.
 */
public interface EmailNotifier {

    void send(UUID userId, String subject, String body);
}

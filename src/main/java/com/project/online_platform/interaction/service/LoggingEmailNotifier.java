package com.project.online_platform.interaction.service;

import java.util.Collection;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.project.online_platform.interaction.entity.NotificationType;

/**
 * Default adapter: no message leaves the process. It logs the type and the number of recipients at DEBUG and nothing
 * else (no user id, address, title or text), so enabling debug logging does not put personal data into the logs.
 * Replace it by another {@link EmailNotifier} bean when real delivery is added.
 */
@Component
class LoggingEmailNotifier implements EmailNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailNotifier.class);

    @Override
    public void send(NotificationType type, Collection<UUID> userIds, String title, String message, String link) {
        log.debug("Email notification {} would be sent to {} recipient(s)", type, userIds.size());
    }
}

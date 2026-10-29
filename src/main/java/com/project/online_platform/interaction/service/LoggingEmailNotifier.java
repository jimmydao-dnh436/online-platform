package com.project.online_platform.interaction.service;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Development mail adapter: the message is written to the log (FR-INT-12). */
@Component
public class LoggingEmailNotifier implements EmailNotifier {

    private static final Logger log = LoggerFactory.getLogger(LoggingEmailNotifier.class);

    @Override
    public void send(UUID userId, String subject, String body) {
        log.info("Email notification to user {}: {} - {}", userId, subject, body);
    }
}

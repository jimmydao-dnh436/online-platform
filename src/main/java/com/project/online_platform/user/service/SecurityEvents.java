package com.project.online_platform.user.service;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Security events as one structured log line each, under one logger name so that they can be filtered. Only the event
 * and the user id are written: never a token, a password, an e-mail or the identifier somebody typed.
 */
final class SecurityEvents {

    private static final Logger log = LoggerFactory.getLogger(SecurityEvents.class);

    enum Type {
        LOGIN_FAILED, REFRESH_TOKEN_REUSE, PASSWORD_CHANGED, PASSWORD_RESET
    }

    private SecurityEvents() {
    }

    /** @param userId {@code null} when no account is known for the attempt */
    static void record(Type type, UUID userId) {
        log.info("security_event={} userId={}", type, userId == null ? "unknown" : userId);
    }
}

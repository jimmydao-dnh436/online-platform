package com.project.online_platform.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
class PasswordResetEmailSender {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetEmailSender.class);
    private static final int MAX_ATTEMPTS = 3;

    void sendWithRetry(String toEmail, String rawResetToken) {
        int attempt = 0;
        while (attempt < MAX_ATTEMPTS) {
            attempt++;
            try {
                deliver(toEmail, rawResetToken);
                return;
            } catch (RuntimeException ex) {
                log.warn("Failed to send password reset email (attempt {}/{})", attempt, MAX_ATTEMPTS, ex);
                if (attempt >= MAX_ATTEMPTS) {
                    throw ex;
                }
            }
        }
    }

    /**
     * Stub delivery until an SMTP adapter is configured (D7). Never logs the raw reset token at any level so
     * credentials cannot leak into application logs, nor the address, which is personal data.
     */
    protected void deliver(String toEmail, String rawResetToken) {
        log.debug("[MAIL-STUB] Password reset email dispatched");
    }
}

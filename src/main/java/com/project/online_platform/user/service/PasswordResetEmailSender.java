package com.project.online_platform.user.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
class PasswordResetEmailSender {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetEmailSender.class);
    private static final int MAX_ATTEMPTS = 3;

    void sendWithRetry(String toEmail, String rawResetToken){
        int attempt = 0;
        while (attempt < MAX_ATTEMPTS){
            attempt++;
            try {
                deliver(toEmail, rawResetToken);
                return;
            } catch (RuntimeException ex){
                log.warn("Failed to send password reset email (attempt {}/{})", attempt, MAX_ATTEMPTS, ex);
                if (attempt >= MAX_ATTEMPTS) {
                    throw ex;
                }
            }
        }
    }

    /** Stub delivery for local development: logs the reset token so it can be tested via Postman/Swagger. */
    protected void deliver(String toEmail, String rawResetToken) {
        log.info("[MAIL-STUB] Password reset link for {}: http://localhost:5173/reset-password?token={}",
                toEmail, rawResetToken);
    }
}

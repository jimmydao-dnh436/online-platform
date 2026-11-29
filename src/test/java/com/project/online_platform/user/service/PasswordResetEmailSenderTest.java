package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;

class PasswordResetEmailSenderTest {

    @Test
    void retriesUpToThreeTimesAndSucceedsOnThirdAttempt() {
        AtomicInteger attempts = new AtomicInteger();
        PasswordResetEmailSender sender = new PasswordResetEmailSender() {
            @Override
            protected void deliver(String toEmail, String rawResetToken) {
                if (attempts.incrementAndGet() < 3) {
                    throw new RuntimeException("Temporary SMTP error");
                }
            }
        };

        sender.sendWithRetry("learner@example.com", "token-123");

        assertThat(attempts.get()).isEqualTo(3);
    }

    @Test
    void throwsExceptionAfterExhaustingAllThreeAttempts() {
        AtomicInteger attempts = new AtomicInteger();
        PasswordResetEmailSender sender = new PasswordResetEmailSender() {
            @Override
            protected void deliver(String toEmail, String rawResetToken) {
                attempts.incrementAndGet();
                throw new RuntimeException("Permanent SMTP failure");
            }
        };

        assertThatThrownBy(() -> sender.sendWithRetry("learner@example.com", "token-123"))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Permanent SMTP failure");
        assertThat(attempts.get()).isEqualTo(3);
    }
}
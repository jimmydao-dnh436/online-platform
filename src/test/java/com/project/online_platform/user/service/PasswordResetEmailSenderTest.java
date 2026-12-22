package com.project.online_platform.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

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

    @Test
    void defaultStubNeverLogsTheRawResetTokenOrTheAddress() {
        Logger logger = (Logger) LoggerFactory.getLogger(PasswordResetEmailSender.class);
        Level previous = logger.getLevel();
        logger.setLevel(Level.TRACE);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            String secretToken = "super-secret-reset-token-value";
            new PasswordResetEmailSender().sendWithRetry("learner@example.com", secretToken);

            for (ILoggingEvent event : appender.list) {
                assertThat(event.getFormattedMessage()).doesNotContain(secretToken, "learner@example.com");
            }
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previous);
        }
    }
}
